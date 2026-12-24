package com.activa73.evdata.data.repository

import com.activa73.evdata.data.telemetry.SecureTokenStore
import com.activa73.evdata.data.telemetry.kamereon.KamereonTelemetryProvider
import com.activa73.evdata.domain.model.RenaultCredentials
import com.activa73.evdata.domain.repository.RenaultCredentialsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RenaultCredentialsRepositoryImpl @Inject constructor(
    private val secureTokenStore: SecureTokenStore,
    private val kamereonTelemetryProvider: KamereonTelemetryProvider,
) : RenaultCredentialsRepository {

    private val _credentials = MutableStateFlow(secureTokenStore.loadCredentials())
    override val credentials: StateFlow<RenaultCredentials> = _credentials.asStateFlow()

    override fun currentCredentials(): RenaultCredentials = _credentials.value

    override suspend fun saveCredentials(credentials: RenaultCredentials) {
        withContext(Dispatchers.IO) {
            val normalized = credentials.normalized()
            secureTokenStore.saveCredentials(normalized)
            kamereonTelemetryProvider.resetSessionCache()
            _credentials.value = secureTokenStore.loadCredentials()
        }
    }

    override suspend fun clearCredentials() {
        withContext(Dispatchers.IO) {
            secureTokenStore.saveCredentials(RenaultCredentials())
            secureTokenStore.clear()
            kamereonTelemetryProvider.resetSessionCache()
            _credentials.value = RenaultCredentials()
        }
    }

    override suspend fun testConnection(): Result<String> = withContext(Dispatchers.IO) {
        runCatching { kamereonTelemetryProvider.verifyConnection() }
    }
}
