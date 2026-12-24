package com.r5companion.domain.repository

import com.r5companion.domain.model.CloudAccountState
import kotlinx.coroutines.flow.Flow

interface CloudAccountRepository {
    val state: Flow<CloudAccountState>

    suspend fun signIn(email: String, password: String): Result<Unit>
    suspend fun signUp(email: String, password: String): Result<Unit>
    suspend fun signOut(): Result<Unit>
}
