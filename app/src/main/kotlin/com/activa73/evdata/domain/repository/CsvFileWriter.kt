package com.activa73.evdata.domain.repository

/** abstraction d'écriture fichier, implémentée côté data avec le Context Android. */
interface CsvFileWriter {
    fun write(name: String, content: String): String
    fun writeBytes(name: String, bytes: ByteArray): String
}
