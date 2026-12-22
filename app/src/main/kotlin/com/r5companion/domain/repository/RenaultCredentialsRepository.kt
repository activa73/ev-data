package com.r5companion.domain.repository

import com.r5companion.domain.model.RenaultCredentials
import kotlinx.coroutines.flow.StateFlow

interface RenaultCredentialsRepository {
    val credentials: StateFlow<RenaultCredentials>
    fun currentCredentials(): RenaultCredentials
    suspend fun saveCredentials(credentials: RenaultCredentials)
    suspend fun clearCredentials()
    suspend fun testConnection(): Result<String>
}
