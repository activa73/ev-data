package com.r5companion.data.telemetry.kamereon

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GigyaLoginResponse(
    @SerialName("sessionInfo") val sessionInfo: SessionInfo? = null,
    @SerialName("errorCode") val errorCode: Int? = null,
    @SerialName("errorMessage") val errorMessage: String? = null,
) {
    @Serializable
    data class SessionInfo(@SerialName("cookieValue") val cookieValue: String? = null)
}

@Serializable
data class GigyaJwtResponse(
    @SerialName("id_token") val idToken: String? = null,
    @SerialName("errorCode") val errorCode: Int? = null,
)

@Serializable
data class GigyaAccountResponse(val data: Data? = null) {
    @Serializable
    data class Data(@SerialName("personId") val personId: String? = null)
}

@Serializable
data class PersonResponse(val accounts: List<Account>? = null) {
    @Serializable
    data class Account(@SerialName("accountId") val accountId: String? = null)
}

@Serializable
data class VehiclesResponse(val accounts: List<Account>? = null) {
    @Serializable
    data class Account(val vehicles: List<Vehicle>? = null)

    @Serializable
    data class Vehicle(val vin: String? = null)
}

@Serializable
data class BatteryStatusResponse(
    @SerialName("batteryStatus") val batteryStatus: BatteryStatus? = null,
) {
    @Serializable
    data class BatteryStatus(
        @SerialName("batteryLevel") val batteryLevel: Int? = null,
        @SerialName("remainingRange") val remainingRange: Double? = null,
        @SerialName("chargingStatus") val chargingStatus: Status? = null,
        @SerialName("chargingPower") val chargingPower: Double? = null,
    )

    @Serializable
    data class Status(val code: String? = null)
}

@Serializable
data class CockpitResponse(@SerialName("cockpit") val cockpit: Cockpit? = null) {
    @Serializable
    data class Cockpit(@SerialName("mileage") val mileage: Double? = null)
}

@Serializable
data class LocationResponse(@SerialName("location") val location: Location? = null) {
    @Serializable
    data class Location(val latitude: Double? = null, val longitude: Double? = null)
}

@Serializable
data class HvacResponse(@SerialName("hvacStatus") val hvacStatus: Status? = null) {
    @Serializable
    data class Status(val code: String? = null)
}

@Serializable
data class VehicleDetailsResponse(
    @SerialName("vehicleDetails") val vehicleDetails: VehicleDetailsDto? = null,
)

@Serializable
data class VehicleDetailsDto(
    val vin: String? = null,
    val brand: DetailsGroupDto? = null,
    val model: DetailsGroupDto? = null,
    val energy: DetailsGroupDto? = null,
    @SerialName("engineEnergyType") val engineEnergyType: String? = null,
)

@Serializable
data class DetailsGroupDto(
    val code: String? = null,
    val label: String? = null,
    val group: String? = null,
)
