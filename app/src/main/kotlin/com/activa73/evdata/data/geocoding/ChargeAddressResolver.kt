package com.activa73.evdata.data.geocoding

import com.activa73.evdata.domain.model.Charge
import javax.inject.Inject

/** Résout l'adresse d'une recharge à partir de ses coordonnées GPS. */
class ChargeAddressResolver @Inject constructor(
    private val reverseGeocoder: ReverseGeocoder,
) {
    fun fallback(charge: Charge): String = NO_ADDRESS

    suspend fun resolve(charge: Charge): String {
        val latitude = charge.latitude ?: return NO_ADDRESS
        val longitude = charge.longitude ?: return NO_ADDRESS
        return reverseGeocoder.resolve(latitude, longitude) ?: NO_ADDRESS
    }

    private companion object {
        const val NO_ADDRESS = "Adresse indisponible"
    }
}
