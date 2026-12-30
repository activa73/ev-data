package com.activa73.evdata.data.telemetry.kamereon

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
    data class VehicleLink(
        val vin: String? = null,
        val vehicleDetails: VehicleDetailsDto? = null,
    )
}

@Serializable
data class BatteryStatusResponse(
    @SerialName("data") val data: Data? = null,
) {
    @Serializable
    data class Data(val attributes: Attributes? = null)

    @Serializable
    data class Attributes(
        @SerialName("timestamp") val timestamp: String? = null,
        @SerialName("batteryLevel") val batteryLevel: Int? = null,
        @SerialName("batteryAutonomy") val batteryAutonomy: Double? = null,
        @SerialName("batteryTemperature") val batteryTemperature: Double? = null,
        @SerialName("batteryCapacity") val batteryCapacity: Double? = null,
        @SerialName("batteryAvailableEnergy") val batteryAvailableEnergy: Double? = null,
        @SerialName("chargingStatus") val chargingStatus: Double? = null,
        @SerialName("chargingInstantaneousPower") val chargingInstantaneousPower: Double? = null,
        @SerialName("chargingRemainingTime") val chargingRemainingTime: Int? = null,
        @SerialName("plugStatus") val plugStatus: Int? = null,
        @SerialName("V2L_SystemStatusDisplay") val v2lStatusDisplay: Int? = null,
        @SerialName("chargingStatusLastUpdateDateTime")
        val chargingStatusLastUpdate: String? = null,
        @SerialName("chargingRemainingTimeLastUpdateDateTime")
        val chargingRemainingLastUpdate: String? = null,
    )

    val attributes: Attributes? get() = data?.attributes
    val batteryPct: Int? get() = attributes?.batteryLevel?.takeIf { it in 1..100 }
    val rangeKm: Double? get() = attributes?.batteryAutonomy
    val chargingStatus: Double? get() = attributes?.chargingStatus
    val chargingPowerKw: Double? get() = attributes?.chargingInstantaneousPower
}

@Serializable
data class CockpitResponse(
    @SerialName("data") val data: Data? = null,
    @SerialName("cockpit") val cockpit: Cockpit? = null,
) {
    @Serializable
    data class Data(val attributes: Attributes? = null)

    @Serializable
    data class Attributes(
        @SerialName("fuelQuantity") val fuelQuantity: Double? = null,
        @SerialName("totalMileage") val totalMileage: Double? = null,
        @SerialName("timestamp") val timestamp: String? = null,
    )

    @Serializable
    data class Cockpit(@SerialName("mileage") val mileage: Double? = null)

    val odometerKm: Double? get() = data?.attributes?.totalMileage ?: cockpit?.mileage
    val fuelQuantity: Double? get() = data?.attributes?.fuelQuantity
    val updatedAtRaw: String? get() = data?.attributes?.timestamp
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
        @SerialName("lastUpdateTime") val lastUpdateTime: String? = null,
    )

    @Serializable
    data class Location(val latitude: Double? = null, val longitude: Double? = null)

    val latitude: Double? get() = data?.attributes?.latitude ?: location?.latitude
    val longitude: Double? get() = data?.attributes?.longitude ?: location?.longitude
    val updatedAtRaw: String? get() = data?.attributes?.lastUpdateTime
}

@Serializable
data class HvacResponse(
    @SerialName("data") val data: Data? = null,
    @SerialName("hvacStatus") val hvacStatus: Status? = null,
) {
    @Serializable
    data class Data(val attributes: Attributes? = null)

    @Serializable
    data class Attributes(
        @SerialName("hvacStatus") val hvacStatus: String? = null,
        @SerialName("internalTemperature") val internalTemperature: Double? = null,
        @SerialName("socThreshold") val socThreshold: Double? = null,
        @SerialName("lastUpdateTime") val lastUpdateTime: String? = null,
    )

    @Serializable
    data class Status(val code: String? = null)

    val statusCode: String? get() = data?.attributes?.hvacStatus ?: hvacStatus?.code
    val internalTemperatureC: Double? get() = data?.attributes?.internalTemperature
    val socThresholdPct: Double? get() = data?.attributes?.socThreshold
    val updatedAtRaw: String? get() = data?.attributes?.lastUpdateTime
}

@Serializable
data class VehicleDetailsDto(
    val vin: String? = null,
    val registrationNumber: String? = null,
    val registrationDate: String? = null,
    @SerialName("firstRegistrationDate") val firstRegistrationDate: String? = null,
    val manufacturingDate: String? = null,
    val deliveryDate: String? = null,
    val passToSalesDate: String? = null,
    val brand: DetailsGroupDto? = null,
    val model: DetailsGroupDto? = null,
    val energy: DetailsGroupDto? = null,
    val battery: DetailsGroupDto? = null,
    val gearbox: DetailsGroupDto? = null,
    val bodyType: DetailsGroupDto? = null,
    val steeringSide: DetailsGroupDto? = null,
    val radioType: DetailsGroupDto? = null,
    val tcu: DetailsGroupDto? = null,
    val family: DetailsGroupDto? = null,
    val version: DetailsGroupDto? = null,
    val deliveryCountry: DetailsGroupDto? = null,
    val registrationCountry: DetailsGroupDto? = null,
    val geographicalDeliveryArea: DetailsGroupDto? = null,
    @SerialName("engineEnergyType") val engineEnergyType: String? = null,
    val batteryType: String? = null,
    val engineType: String? = null,
    val engineRatio: String? = null,
    val yearsOfMaintenance: Int? = null,
    val connectivityTechnology: String? = null,
    val easyConnectStore: Boolean? = null,
    val electrical: Boolean? = null,
    val premiumSubscribed: Boolean? = null,
    val radioCode: String? = null,
    val vcd: String? = null,
)

@Serializable
data class DetailsGroupDto(
    val code: String? = null,
    val label: String? = null,
    val group: String? = null,
)

@Serializable
data class EvSettingsResponse(
    val lastSettingsUpdateTimestamp: String? = null,
    val delegatedActivated: Boolean? = null,
    val chargeModeRq: String? = null,
    val chargeTimeStart: String? = null,
    val chargeDuration: Int? = null,
    val preconditioningTemperature: Double? = null,
    val preconditioningHeatedStrgWheel: Boolean? = null,
    val preconditioningHeatedRightSeat: Boolean? = null,
    val preconditioningHeatedLeftSeat: Boolean? = null,
    val programs: List<EvProgramDto>? = null,
)

@Serializable
data class EvProgramDto(
    val programActivationStatus: Boolean? = null,
    val programType: String? = null,
    val programDepartureTime: String? = null,
    @SerialName("programActivationMonday") val monday: Boolean? = null,
    @SerialName("programActivationTuesday") val tuesday: Boolean? = null,
    @SerialName("programActivationWednesday") val wednesday: Boolean? = null,
    @SerialName("programActivationThursday") val thursday: Boolean? = null,
    @SerialName("programActivationFriday") val friday: Boolean? = null,
    @SerialName("programActivationSaturday") val saturday: Boolean? = null,
    @SerialName("programActivationSunday") val sunday: Boolean? = null,
)

@Serializable
data class EvSocLevelsResponse(
    val lastEnergyUpdateTimestamp: String? = null,
    val socMin: Int? = null,
    val socTarget: Int? = null,
)

@Serializable
data class VehicleContractDto(
    val code: String? = null,
    val type: String? = null,
    val description: String? = null,
    val status: String? = null,
    val statusLabel: String? = null,
    val startDate: String? = null,
    val endDate: String? = null,
    val durationMonths: Int? = null,
    val connectivityType: String? = null,
    val manager: String? = null,
    val salesOption: String? = null,
    val price: String? = null,
    val currency: String? = null,
    val conditions: List<VehicleContractConditionDto>? = null,
)

@Serializable
data class VehicleContractConditionDto(
    val startDate: String? = null,
    val endDate: String? = null,
    val mileageUnit: String? = null,
    val unlimitedMileage: Boolean? = null,
    val maximumMileage: Int? = null,
)
