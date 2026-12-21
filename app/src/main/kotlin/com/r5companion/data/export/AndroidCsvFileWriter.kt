package com.r5companion.data.export

import com.r5companion.domain.repository.CsvFileWriter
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
}
