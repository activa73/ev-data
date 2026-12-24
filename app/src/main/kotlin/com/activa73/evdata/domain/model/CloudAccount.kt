package com.activa73.evdata.domain.model

/** État du compte Supabase partagé (même email/mot de passe sur les deux téléphones). */
sealed interface CloudAccountState {
    data object Loading : CloudAccountState
    data object SignedOut : CloudAccountState
    data class SignedIn(val userId: String, val email: String) : CloudAccountState
}
