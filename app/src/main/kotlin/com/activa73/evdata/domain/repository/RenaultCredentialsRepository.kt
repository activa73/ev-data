package com.activa73.evdata.domain.repository

import com.activa73.evdata.domain.model.RenaultCredentials
import kotlinx.coroutines.flow.StateFlow

interface RenaultCredentialsRepository {
    val credentials: StateFlow<RenaultCredentials>
    fun currentCredentials(): RenaultCredentials
    suspend fun saveCredentials(credentials: RenaultCredentials)
    suspend fun clearCredentials()
    suspend fun testConnection(): Result<String>
}
