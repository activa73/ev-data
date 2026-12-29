package com.activa73.evdata.data.telemetry.obd.capture

import java.security.MessageDigest

/** Vérification locale du code PIN du mode caché OBD capture (jamais en clair). */
object ObdCapturePin {
    const val CODE_LENGTH = 4

    private const val SALT = "evdata-obd-capture::v1::6f3a9c"
    private const val HASH_HEX = "9eb102377a56cbd427755bf97df79d592a5ca4e9b99714a6bbc74037c4452093"

    fun verify(code: String): Boolean {
        if (code.length != CODE_LENGTH || code.any { it !in '0'..'9' }) return false
        return PinHasher.matches(code, SALT, HASH_HEX)
    }
}

internal object PinHasher {
    fun matches(code: String, salt: String, expectedHashHex: String): Boolean {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest((salt + code).toByteArray(Charsets.UTF_8))
        val expected = expectedHashHex.hexToBytesOrNull() ?: return false
        return MessageDigest.isEqual(digest, expected)
    }

    private fun String.hexToBytesOrNull(): ByteArray? {
        if (length % 2 != 0 || any { it !in '0'..'9' && it !in 'a'..'f' && it !in 'A'..'F' }) {
            return null
        }
        return ByteArray(length / 2) { index ->
            substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }
    }
}
