package com.activa73.evdata.domain.model

enum class RestoreMode { MERGE, REPLACE }

data class BackupOverview(
    val schemaVersion: Int,
    val exportedAt: String,
    val tripCount: Int,
    val chargeCount: Int,
    val pointCount: Int,
    val placeCount: Int,
    val chargeSampleCount: Int = 0,
)

data class BackupExport(
    val json: String,
    val overview: BackupOverview,
)

data class RestoreResult(
    val tripsAdded: Int,
    val tripsUpdated: Int,
    val tripsSkipped: Int,
    val chargesAdded: Int,
    val chargesUpdated: Int,
    val chargesSkipped: Int,
    val placesRestored: Int,
    val pointsRestored: Int,
    val chargeSamplesRestored: Int = 0,
    val settingsRestored: Boolean,
)
