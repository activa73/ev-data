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
    data class Account(
        @SerialName("accountId") val accountId: String? = null,
        @SerialName("accountType") val accountType: String? = null,
        @SerialName("accountStatus") val accountStatus: String? = null,
    )
}

@Serializable
data class VehiclesResponse(
    @SerialName("accountId") val accountId: String? = null,
    @SerialName("vehicleLinks") val vehicleLinks: List<VehicleLink>? = null,
) {
    @Serializable
    data class VehicleLink(val vin: String? = null)
}

@Serializable
data class BatteryStatusResponse(
    @SerialName("data") val data: Data? = null,
) {
    @Serializable
    data class Data(val attributes: Attributes? = null)

    @Serializable
    data class Attributes(
        @SerialName("batteryLevel") val batteryLevel: Int? = null,
        @SerialName("batteryAutonomy") val batteryAutonomy: Double? = null,
        @SerialName("chargingStatus") val chargingStatus: Double? = null,
        @SerialName("chargingInstantaneousPower") val chargingInstantaneousPower: Double? = null,
        @SerialName("plugStatus") val plugStatus: Int? = null,
    )

    val batteryPct: Int? get() = data?.attributes?.batteryLevel
    val rangeKm: Double? get() = data?.attributes?.batteryAutonomy
    val chargingStatus: Double? get() = data?.attributes?.chargingStatus
    val chargingPowerKw: Double? get() = data?.attributes?.chargingInstantaneousPower
}

@Serializable
data class CockpitResponse(
    @SerialName("data") val data: Data? = null,
    @SerialName("cockpit") val cockpit: Cockpit? = null,
) {
    @Serializable
    data class Data(val attributes: Attributes? = null)

    @Serializable
    data class Attributes(@SerialName("totalMileage") val totalMileage: Double? = null)

    @Serializable
    data class Cockpit(@SerialName("mileage") val mileage: Double? = null)

    val odometerKm: Double? get() = data?.attributes?.totalMileage ?: cockpit?.mileage
}

@Serializable
data class LocationResponse(
    @SerialName("data") val data: Data? = null,
    @SerialName("location") val location: Location? = null,
) {
    @Serializable
    data class Data(val attributes: Attributes? = null)

    @Serializable
    data class Attributes(
        @SerialName("gpsLatitude") val latitude: Double? = null,
        @SerialName("gpsLongitude") val longitude: Double? = null,
    )

    @Serializable
    data class Location(val latitude: Double? = null, val longitude: Double? = null)

    val latitude: Double? get() = data?.attributes?.latitude ?: location?.latitude
    val longitude: Double? get() = data?.attributes?.longitude ?: location?.longitude
}

@Serializable
data class HvacResponse(
    @SerialName("data") val data: Data? = null,
    @SerialName("hvacStatus") val hvacStatus: Status? = null,
) {
    @Serializable
    data class Data(val attributes: Attributes? = null)

    @Serializable
    data class Attributes(@SerialName("hvacStatus") val hvacStatus: String? = null)

    @Serializable
    data class Status(val code: String? = null)

    val statusCode: String? get() = data?.attributes?.hvacStatus ?: hvacStatus?.code
}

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
