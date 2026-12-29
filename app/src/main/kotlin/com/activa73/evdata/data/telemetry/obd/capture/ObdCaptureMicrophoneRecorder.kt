package com.activa73.evdata.data.telemetry.obd.capture

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.Environment
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Enregistrement microphone local (AAC/M4A) pendant la lecture continue.
 * Aucun envoi cloud, fichier dans le stockage externe propre à l'application.
 */
class ObdCaptureMicrophoneRecorder(
    private val context: Context,
    private val timeProvider: () -> Long = { System.currentTimeMillis() },
) {
    private var recorder: MediaRecorder? = null
    private var currentFile: File? = null

    var lastFilePath: String? = null
        private set

    val isRecording: Boolean get() = recorder != null

    /** Démarre l'enregistrement et retourne le chemin du fichier créé. */
    fun start(): Result<String> {
        if (recorder != null) {
            return Result.success(currentFile?.absolutePath.orEmpty())
        }
        lastFilePath = null
        return runCatching {
            val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC)
                ?: context.filesDir
            val directory = File(baseDir, "obd_capture").apply { mkdirs() }
            val stamp = fileNameFormatter.format(
                Instant.ofEpochMilli(timeProvider()).atZone(ZoneId.systemDefault()),
            )
            val file = File(directory, "${stamp}_OBDCaptureAudio.m4a")
            val newRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            try {
                newRecorder.apply {
                    setAudioSource(MediaRecorder.AudioSource.MIC)
                    setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    setAudioEncodingBitRate(AUDIO_BITRATE)
                    setAudioSamplingRate(AUDIO_SAMPLE_RATE)
                    setOutputFile(file.absolutePath)
                    prepare()
                    start()
                }
            } catch (error: Exception) {
                runCatching { newRecorder.release() }
                throw error
            }
            recorder = newRecorder
            currentFile = file
            file.absolutePath
        }
    }

    /** Arrête l'enregistrement et retourne le chemin du fichier si un enregistrement était actif. */
    fun stop(): String? {
        val active = recorder ?: return null
        val path = currentFile?.absolutePath
        recorder = null
        currentFile = null
        runCatching { active.stop() }
        runCatching { active.reset() }
        runCatching { active.release() }
        lastFilePath = path
        return path
    }

    companion object {
        private const val AUDIO_BITRATE = 128_000
        private const val AUDIO_SAMPLE_RATE = 44_100
        private val fileNameFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
    }
}
