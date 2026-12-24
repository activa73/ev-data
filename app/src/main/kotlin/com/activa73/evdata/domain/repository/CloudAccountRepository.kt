package com.activa73.evdata.domain.repository

import com.activa73.evdata.domain.model.CloudAccountState
import kotlinx.coroutines.flow.Flow

interface CloudAccountRepository {
    val state: Flow<CloudAccountState>

    suspend fun signIn(email: String, password: String): Result<Unit>
    suspend fun signUp(email: String, password: String): Result<Unit>
    suspend fun signOut(): Result<Unit>
}
