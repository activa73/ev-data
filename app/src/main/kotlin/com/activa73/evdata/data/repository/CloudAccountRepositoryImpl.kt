package com.activa73.evdata.data.repository

import com.activa73.evdata.data.remote.supabase.SupabaseDataSource
import com.activa73.evdata.domain.model.CloudAccountState
import com.activa73.evdata.domain.repository.CloudAccountRepository
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CloudAccountRepositoryImpl @Inject constructor(
    private val dataSource: SupabaseDataSource,
) : CloudAccountRepository {

    override val state: Flow<CloudAccountState> = dataSource.sessionStatus
        .map { status ->
            when (status) {
                is SessionStatus.Authenticated -> {
                    val user = status.session.user
                    val email = user?.email
                    if (user != null && !email.isNullOrBlank()) {
                        CloudAccountState.SignedIn(userId = user.id, email = email)
                    } else {
                        // Ancienne session anonyme : traitée comme déconnectée.
                        CloudAccountState.SignedOut
                    }
                }
                is SessionStatus.NotAuthenticated -> CloudAccountState.SignedOut
                is SessionStatus.Initializing,
                is SessionStatus.RefreshFailure,
                -> CloudAccountState.Loading
            }
        }
        .distinctUntilChanged()

    override suspend fun signIn(email: String, password: String): Result<Unit> =
        runCatching { dataSource.signIn(email, password) }

    override suspend fun signUp(email: String, password: String): Result<Unit> =
        runCatching { dataSource.signUp(email, password) }

    override suspend fun signOut(): Result<Unit> =
        runCatching { dataSource.signOut() }
}
