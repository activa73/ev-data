package com.activa73.evdata.data.export

import com.activa73.evdata.domain.repository.CsvFileWriter
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject

class AndroidCsvFileWriter @Inject constructor(
    @ApplicationContext private val context: android.content.Context,
) : CsvFileWriter {

    override fun write(name: String, content: String): String {
        val directory = File(context.filesDir, "exports").apply { mkdirs() }
        val file = File(directory, name)
        file.writeText(content, Charsets.UTF_8)
        return file.absolutePath
    }

    override fun writeBytes(name: String, bytes: ByteArray): String {
        val directory = File(context.filesDir, "exports").apply { mkdirs() }
        val file = File(directory, name)
        file.writeBytes(bytes)
        return file.absolutePath
    }
}
