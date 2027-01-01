package com.activa73.evdata.data.telemetry.obd

import java.util.Locale

/** Réponse UDS 0x22 (`22 <DID>`) décodée depuis la sortie texte d'un adaptateur ELM327/vLinker. */
sealed interface ObdUdsResponse {
    data class Data(val did: Int, val payload: List<Int>) : ObdUdsResponse
    data object NoData : ObdUdsResponse
    data class NegativeResponse(val service: Int, val nrc: Int) : ObdUdsResponse
    data class Error(val reason: String) : ObdUdsResponse
    data class Malformed(val reason: String) : ObdUdsResponse
}

/**
 * Décodeur UDS 0x22 pur, sans dépendance Android.
 *
 * Formats acceptés :
 * - réponse simple sans en-tête : `62 90 02 13 88` ;
 * - trame ISO-TP simple sans en-tête : `05 62 90 02 13 88` ;
 * - trames ISO-TP multi-trames, avec ou sans en-tête CAN (`7E8`, `18DADAF1`),
 *   premier octet `1n` puis trames `2n` ; les trames de flux `3n` sont ignorées ;
 * - sortie ELM327 numérotée (`0: 62 ...`, `1: ...`) ;
 * - `NO DATA`, `ERROR`, erreurs CAN et réponse négative `7F 22 <NRC>`.
 */
object ObdUdsDecoder {

    private val lineNumberPrefix = Regex("(?i)(?:^|\\s)[0-9A-F]{1,2}\\s*:\\s*")
    private val spaces = Regex("\\s+")
    private val echoCommand = Regex("^22(?:\\s*[0-9A-F]{4}|(?:\\s+[0-9A-F]{2}){2})$")

    /** Retire les numéros de ligne ELM327 (`0:`, `1:`…`9:`, `A:`…`F:`) d'une trame. */
    internal fun stripLineNumbers(text: String): String = lineNumberPrefix.replace(text, " ")

    fun decode(text: String, expectedDid: Int? = null): ObdUdsResponse {
        val cleaned = text.replace(">", "\n").trim()
        if (cleaned.isEmpty()) return ObdUdsResponse.NoData

        val lines = cleaned.uppercase(Locale.ROOT)
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        if (lines.any { it.contains("NO DATA") }) return ObdUdsResponse.NoData

        val errorLine = lines.firstOrNull { line ->
            line.contains("ERROR") ||
                line == "STOPPED" ||
                line.contains("UNABLE TO CONNECT") ||
                line.contains("BUS BUSY") ||
                line == "?"
        }
        if (errorLine != null) return ObdUdsResponse.Error(errorLine)

        if (lines.all { it.startsWith("SEARCHING") }) return ObdUdsResponse.NoData

        val frames = runCatching { parseFrames(lines) }.getOrElse { error ->
            return ObdUdsResponse.Malformed(error.message ?: "trame invalide")
        }
        if (frames.isEmpty()) return ObdUdsResponse.Malformed("aucune trame hexadécimale")

        val payload = runCatching { reassemble(frames) }.getOrElse { error ->
            return ObdUdsResponse.Malformed(error.message ?: "réponse illisible")
        }
        if (payload.isEmpty()) return ObdUdsResponse.Malformed("réponse vide")

        return when (payload[0]) {
            0x7F -> {
                if (payload.size < 3) {
                    ObdUdsResponse.Malformed("réponse négative tronquée")
                } else {
                    ObdUdsResponse.NegativeResponse(payload[1], payload[2])
                }
            }
            0x62 -> {
                if (payload.size < 3) {
                    ObdUdsResponse.Malformed("réponse positive tronquée (DID absent)")
                } else {
                    val did = (payload[1] shl 8) or payload[2]
                    if (expectedDid != null && did != expectedDid) {
                        ObdUdsResponse.Malformed(
                            "DID reçu ${hex4(did)} différent du DID demandé ${hex4(expectedDid)}",
                        )
                    } else {
                        ObdUdsResponse.Data(did, payload.drop(3))
                    }
                }
            }
            else -> ObdUdsResponse.Malformed(
                "octet de service inattendu ${hex2(payload[0])}",
            )
        }
    }

    private fun parseFrames(lines: List<String>): List<List<Int>> {
        val frames = mutableListOf<List<Int>>()
        for (rawLine in lines) {
            var line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("SEARCHING")) continue
            // Bandeau de longueur ELM327 (ex. « 014 ») sur certaines sorties multi-trames.
            if (Regex("^[0-9A-F]{1,3}$").matches(line)) continue
            line = stripLineNumbers(line).trim()
            if (line.isEmpty() || echoCommand.matches(line)) continue
            val tokens = line.split(spaces).filter { it.isNotEmpty() }
            if (tokens.isEmpty()) continue

            var index = 0
            val first = tokens[0]
            if (isHex(first) && (first.length == 3 || first.length == 8)) {
                // En-tête CAN 11 bits (3 caractères) ou 29 bits (8 caractères).
                index = 1
            }

            val bytes = mutableListOf<Int>()
            for (i in index until tokens.size) {
                val token = tokens[i]
                require(isHex(token)) { "jeton hexadécimal invalide : $token" }
                require(token.length % 2 == 0) { "jeton hexadécimal de longueur impaire : $token" }
                for (j in token.indices step 2) {
                    bytes.add(token.substring(j, j + 2).toInt(16))
                }
            }
            if (bytes.isNotEmpty()) frames.add(bytes)
        }
        return frames
    }

    private fun reassemble(frames: List<List<Int>>): List<Int> {
        if (frames.isEmpty()) throw IllegalArgumentException("aucune trame")
        val firstFrame = frames.first()
        if (firstFrame.isEmpty()) throw IllegalArgumentException("trame vide")
        val firstByte = firstFrame[0]

        // Réponse déjà débarrassée du PCI (ELM327 sans en-têtes) ou lignes numérotées.
        if (firstByte == 0x62 || firstByte == 0x7F) {
            return frames.flatten()
        }

        return when (firstByte ushr 4) {
            0x0 -> {
                // Trame ISO-TP simple : longueur dans les 4 bits de poids faible.
                val length = firstByte and 0x0F
                if (firstFrame.size - 1 < length) {
                    throw IllegalArgumentException("trame ISO-TP simple tronquée")
                }
                firstFrame.subList(1, 1 + length).toList()
            }
            0x1 -> {
                // Première trame multi-trames : longueur sur 12 bits.
                if (firstFrame.size < 2) {
                    throw IllegalArgumentException("première trame ISO-TP tronquée")
                }
                val totalLength = ((firstByte and 0x0F) shl 8) or firstFrame[1]
                if (totalLength <= 0) throw IllegalArgumentException("longueur ISO-TP nulle")
                val out = mutableListOf<Int>()
                out.addAll(firstFrame.drop(2))
                for (frame in frames.drop(1)) {
                    if (frame.isEmpty()) continue
                    when (frame[0] ushr 4) {
                        0x2 -> out.addAll(frame.drop(1))
                        0x3 -> Unit // trame de flux, ignorée
                        else -> Unit
                    }
                    if (out.size >= totalLength) break
                }
                if (out.size < totalLength) {
                    throw IllegalArgumentException(
                        "multi-trame tronquée : ${out.size} octets sur $totalLength",
                    )
                }
                out.take(totalLength)
            }
            else -> throw IllegalArgumentException(
                "octet PCI inattendu ${hex2(firstByte)}",
            )
        }
    }

    private fun isHex(token: String): Boolean =
        token.isNotEmpty() && token.all { it in '0'..'9' || it in 'A'..'F' }

    private fun hex2(value: Int): String = value.toString(16).uppercase().padStart(2, '0')
    private fun hex4(value: Int): String = value.toString(16).uppercase().padStart(4, '0')
}

/** Lecture d'entiers big-endian dans une charge utile de DID (octets 0..255). */
object ObdBytes {
    fun u8(bytes: List<Int>, offset: Int = 0): Int {
        require(bytes.size >= offset + 1) { "troncature : u8 à l'offset $offset sur ${bytes.size} octet(s)" }
        return bytes[offset] and 0xFF
    }

    fun u16(bytes: List<Int>, offset: Int = 0): Int {
        require(bytes.size >= offset + 2) { "troncature : u16 à l'offset $offset sur ${bytes.size} octet(s)" }
        return (u8(bytes, offset) shl 8) or u8(bytes, offset + 1)
    }

    fun s16(bytes: List<Int>, offset: Int = 0): Int {
        val value = u16(bytes, offset)
        return if (value and 0x8000 != 0) value - 0x10000 else value
    }

    fun u24(bytes: List<Int>, offset: Int = 0): Int {
        require(bytes.size >= offset + 3) { "troncature : u24 à l'offset $offset sur ${bytes.size} octet(s)" }
        return (u8(bytes, offset) shl 16) or
            (u8(bytes, offset + 1) shl 8) or
            u8(bytes, offset + 2)
    }

    fun u32(bytes: List<Int>, offset: Int = 0): Long {
        require(bytes.size >= offset + 4) { "troncature : u32 à l'offset $offset sur ${bytes.size} octet(s)" }
        return (u8(bytes, offset).toLong() shl 24) or
            (u8(bytes, offset + 1).toLong() shl 16) or
            (u8(bytes, offset + 2).toLong() shl 8) or
            u8(bytes, offset + 3).toLong()
    }

    fun s32(bytes: List<Int>, offset: Int = 0): Int = u32(bytes, offset).toInt()
}
