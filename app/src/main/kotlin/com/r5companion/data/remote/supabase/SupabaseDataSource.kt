package com.r5companion.data.remote.supabase

import com.r5companion.BuildConfig
import com.r5companion.data.remote.supabase.dto.ChargeDto
import com.r5companion.data.remote.supabase.dto.TripDto
import com.r5companion.data.remote.supabase.dto.TripRouteDto
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.from
import javax.inject.Inject
import javax.inject.Singleton

/** Client officiel supabase-kt (Auth + Postgrest), configuré via BuildConfig/local.properties. */
@Singleton
class SupabaseDataSource @Inject constructor() {

    private val client = createSupabaseClient(
        supabaseUrl = BuildConfig.SUPABASE_URL,
        supabaseKey = BuildConfig.SUPABASE_ANON_KEY,
    ) {
        install(Auth)
        install(Postgrest)
    }

    /** Session anonyme automatique : aucune saisie ni configuration côté utilisateur final. */
    suspend fun ensureSignedIn(): String {
        client.auth.awaitInitialization()
        client.auth.currentUserOrNull()?.id?.let { return it }
        client.auth.signInAnonymously()
        return client.auth.currentUserOrNull()?.id
            ?: error("Session Supabase anonyme indisponible")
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
}
