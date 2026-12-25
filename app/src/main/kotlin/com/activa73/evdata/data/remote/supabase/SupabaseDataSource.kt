package com.activa73.evdata.data.remote.supabase

import com.activa73.evdata.BuildConfig
import com.activa73.evdata.data.remote.supabase.dto.ChargeDto
import com.activa73.evdata.data.remote.supabase.dto.ChargeSampleDto
import com.activa73.evdata.data.remote.supabase.dto.TripDto
import com.activa73.evdata.data.remote.supabase.dto.TripRouteDto
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.SignOutScope
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Client officiel supabase-kt (Auth + Postgrest), configuré via BuildConfig/local.properties. */
@Singleton
class SupabaseDataSource @Inject constructor() {

    private val client = createSupabaseClient(
        supabaseUrl = BuildConfig.SUPABASE_URL,
        supabaseKey = BuildConfig.SUPABASE_ANON_KEY,
    ) {
        install(Auth) {
            // Le reset de session au passage en arrière-plan ferait retomber les
            // requêtes des workers (sync) sur la clé publique au lieu du jeton utilisateur.
            enableLifecycleCallbacks = false
        }
        install(Postgrest)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val sessionStatus: StateFlow<SessionStatus> = client.auth.sessionStatus

    init {
        // Nettoie l'ancienne session anonyme automatique sans toucher aux données locales Room.
        scope.launch { signOutAnonymousIfNeeded() }
    }

    private suspend fun signOutAnonymousIfNeeded() {
        client.auth.awaitInitialization()
        val user = client.auth.currentUserOrNull() ?: return
        if (user.email.isNullOrBlank()) {
            runCatching { client.auth.signOut(SignOutScope.LOCAL) }
        }
    }

    /** Retourne l'utilisateur du compte partagé uniquement s'il est connecté par email. */
    suspend fun currentAccountUserId(): String? {
        client.auth.awaitInitialization()
        val user = client.auth.currentUserOrNull() ?: return null
        if (user.email.isNullOrBlank()) {
            runCatching { client.auth.signOut(SignOutScope.LOCAL) }
            return null
        }
        return user.id
    }

    suspend fun signIn(email: String, password: String) {
        client.auth.awaitInitialization()
        signOutAnonymousIfNeeded()
        client.auth.signInWith(Email) {
            this.email = email.trim()
            this.password = password
        }
    }

    suspend fun signUp(email: String, password: String) {
        client.auth.awaitInitialization()
        signOutAnonymousIfNeeded()
        client.auth.signUpWith(Email) {
            this.email = email.trim()
            this.password = password
        }
    }

    /** Déconnexion locale : l'autre téléphone reste connecté au compte partagé. */
    suspend fun signOut() {
        client.auth.awaitInitialization()
        client.auth.signOut(SignOutScope.LOCAL)
    }

    suspend fun upsertTrips(dtos: List<TripDto>) {
        if (dtos.isNotEmpty()) client.from("trips").upsert(dtos)
    }

    suspend fun upsertRoutes(dtos: List<TripRouteDto>) {
        if (dtos.isNotEmpty()) client.from("trip_routes").upsert(dtos)
    }

    suspend fun upsertCharges(dtos: List<ChargeDto>) {
        if (dtos.isNotEmpty()) client.from("charges").upsert(dtos)
    }

    suspend fun upsertChargeSamples(dtos: List<ChargeSampleDto>) {
        if (dtos.isNotEmpty()) client.from("charge_samples").upsert(dtos)
    }

    suspend fun fetchTrips(userId: String): List<TripDto> =
        client.from("trips")
            .select { filter { eq("user_id", userId) } }
            .decodeList()

    suspend fun fetchRoutes(userId: String): List<TripRouteDto> =
        client.from("trip_routes")
            .select { filter { eq("user_id", userId) } }
            .decodeList()

    suspend fun fetchCharges(userId: String): List<ChargeDto> =
        client.from("charges")
            .select { filter { eq("user_id", userId) } }
            .decodeList()

    suspend fun fetchChargeSamples(userId: String): List<ChargeSampleDto> =
        client.from("charge_samples")
            .select { filter { eq("user_id", userId) } }
            .decodeList()
}
