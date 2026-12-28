package com.activa73.evdata.data.bluetooth

data class BluetoothDeviceCandidate(
    val name: String,
    val address: String,
)

private val VEHICLE_KEYWORDS = listOf(
    "renault", "easylink", "openr", "open r", "r5", "rn5", "clio", "megane",
    "zoe", "captur", "arkana", "austral", "espace", "twingo", "dacia", "spring",
    "my_car", "my car", "mycar",
)

/** Heuristique de tri : remonte les têtes d'affiche Renault à consonance véhicule. */
fun isLikelyVehicleName(name: String): Boolean {
    val normalized = name.lowercase()
    return VEHICLE_KEYWORDS.any { normalized.contains(it) }
}

private val OBD_ADAPTER_KEYWORDS = listOf(
    "vlinker", "v-linker", "vgate", "obd", "elm327", "elm 327",
    "obdlink", "veepeak", "icar pro", "icarpro",
)

/** Heuristique de détection des adaptateurs OBD2 Bluetooth Classic (ex. Vgate vLinker MC). */
fun isLikelyObdAdapterName(name: String): Boolean {
    val normalized = name.lowercase()
    return OBD_ADAPTER_KEYWORDS.any { normalized.contains(it) }
}
