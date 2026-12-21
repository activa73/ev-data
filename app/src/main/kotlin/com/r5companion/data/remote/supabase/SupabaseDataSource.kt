package com.r5companion.data.remote.supabase

import com.r5companion.BuildConfig
import com.r5companion.data.remote.supabase.dto.ChargeDto
import com.r5companion.data.remote.supabase.dto.TripDto
import com.r5companion.data.remote.supabase.dto.TripRouteDto
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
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

    suspend fun signIn() {
        if (BuildConfig.SUPABASE_EMAIL.isBlank() || BuildConfig.SUPABASE_PASSWORD.isBlank()) return
        client.auth.signInWith(Email) {
            email = BuildConfig.SUPABASE_EMAIL
            password = BuildConfig.SUPABASE_PASSWORD
        }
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
