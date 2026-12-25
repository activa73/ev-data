package com.activa73.evdata.data.repository

import com.activa73.evdata.data.local.dao.ChargeDao
import com.activa73.evdata.data.local.dao.ChargingPlaceDao
import com.activa73.evdata.data.mapper.toDomain
import com.activa73.evdata.domain.model.Charge
import com.activa73.evdata.domain.model.ChargeLocation
import com.activa73.evdata.domain.model.ChargingPlace
import com.activa73.evdata.domain.repository.ChargingPlaceRepository
import com.activa73.evdata.domain.repository.SettingsRepository
import com.activa73.evdata.domain.usecase.ComputeChargeCostUseCase
import com.activa73.evdata.domain.util.Geo
import kotlinx.coroutines.flow.first
import kotlinx.datetime.Instant
import javax.inject.Inject
import javax.inject.Singleton

data class ChargeCategory(
    val locationType: ChargeLocation,
    val locationName: String?,
)

/** Règles pures de catégorisation automatique des recharges selon les coordonnées GPS. */
internal object ChargeCategoryPolicy {
    private const val IGNORED_DEFAULT_NAME = "EXTERIEUR"

    fun meaningfulName(name: String?): String? =
        name?.trim()?.takeIf {
            it.isNotEmpty() && !it.equals(IGNORED_DEFAULT_NAME, ignoreCase = true)
        }

    fun categoryOf(locationType: ChargeLocation, locationName: String?): ChargeCategory? {
        val name = meaningfulName(locationName)
        return when {
            locationType == ChargeLocation.DOMICILE ||
                name.equals("DOMICILE", ignoreCase = true) ->
                ChargeCategory(ChargeLocation.DOMICILE, "DOMICILE")
            locationType == ChargeLocation.TRAVAIL ||
                name.equals("TRAVAIL", ignoreCase = true) ->
                ChargeCategory(ChargeLocation.TRAVAIL, "TRAVAIL")
            name != null -> ChargeCategory(locationType, name)
            else -> null
        }
    }

    fun needsHomeCost(
        locationType: ChargeLocation,
        locationName: String?,
        endTime: Instant?,
        energyAddedKwh: Double?,
        costEur: Double?,
    ): Boolean =
        endTime != null &&
            energyAddedKwh != null &&
            costEur == null &&
            categoryOf(locationType, locationName)?.locationType == ChargeLocation.DOMICILE

    fun resolve(
        latitude: Double,
        longitude: Double,
        charges: List<Charge>,
        places: List<ChargingPlace>,
        radiusMeters: Double = ChargingPlaceRepository.MATCH_RADIUS_M,
    ): ChargeCategory? {
        val chargeCandidates = charges.mapNotNull { charge ->
            if (charge.duplicateOf != null) return@mapNotNull null
            val lat = charge.latitude ?: return@mapNotNull null
            val lon = charge.longitude ?: return@mapNotNull null
            val category = categoryOf(charge.locationType, charge.locationName)
                ?: return@mapNotNull null
            val distance = Geo.distanceMeters(latitude, longitude, lat, lon)
            if (distance > radiusMeters) {
                null
            } else {
                RankedCandidate(category, distance, sourceRank = 0, id = charge.id)
            }
        }
        val placeCandidates = places.mapNotNull { place ->
            val category = categoryOf(place.locationType, place.name)
                ?: return@mapNotNull null
            val distance = Geo.distanceMeters(latitude, longitude, place.latitude, place.longitude)
            if (distance > radiusMeters) {
                null
            } else {
                RankedCandidate(category, distance, sourceRank = 1, id = place.id)
            }
        }
        return (chargeCandidates + placeCandidates)
            .minWithOrNull(
                compareBy<RankedCandidate>(
                    { it.distanceMeters },
                    { it.sourceRank },
                    { it.id },
                ),
            )
            ?.category
    }

    private data class RankedCandidate(
        val category: ChargeCategory,
        val distanceMeters: Double,
        val sourceRank: Int,
        val id: String,
    )
}

/** Applique la catégorisation automatique aux nouvelles recharges et rattrape les anciennes. */
@Singleton
class ChargeCategoryResolver @Inject constructor(
    private val chargeDao: ChargeDao,
    private val chargingPlaceDao: ChargingPlaceDao,
    private val settingsRepository: SettingsRepository,
    private val computeChargeCostUseCase: ComputeChargeCostUseCase,
) {
    suspend fun resolve(latitude: Double, longitude: Double): ChargeCategory? =
        ChargeCategoryPolicy.resolve(
            latitude = latitude,
            longitude = longitude,
            charges = chargeDao.findAllNotDeleted().map { it.toDomain() },
            places = chargingPlaceDao.findAll().map { it.toDomain() },
        )

    suspend fun classifyExisting(now: Instant): Boolean {
        val entities = chargeDao.findAllNotDeleted()
        val categorized = entities
            .map { it.toDomain() }
            .filter { charge ->
                charge.duplicateOf == null &&
                    ChargeCategoryPolicy.categoryOf(charge.locationType, charge.locationName) != null
            }
        val places = chargingPlaceDao.findAll().map { it.toDomain() }
        if (categorized.isEmpty() && places.none {
                ChargeCategoryPolicy.categoryOf(it.locationType, it.name) != null
            }
        ) {
            return false
        }
        var changed = false
        val settings = settingsRepository.settings.first()
        entities.forEach { entity ->
            if (entity.duplicateOf != null) return@forEach
            val wasCategorized =
                ChargeCategoryPolicy.categoryOf(entity.locationType, entity.locationName) != null
            val category = if (wasCategorized) {
                null
            } else {
                val latitude = entity.latitude ?: return@forEach
                val longitude = entity.longitude ?: return@forEach
                ChargeCategoryPolicy.resolve(
                    latitude = latitude,
                    longitude = longitude,
                    charges = categorized,
                    places = places,
                )
            }
            if (!wasCategorized && category == null) return@forEach
            val updatedType = category?.locationType ?: entity.locationType
            val updatedName = category?.locationName ?: entity.locationName
            val updatedCost = if (
                ChargeCategoryPolicy.needsHomeCost(
                    locationType = updatedType,
                    locationName = updatedName,
                    endTime = entity.endTime,
                    energyAddedKwh = entity.energyAddedKwh,
                    costEur = entity.costEur,
                )
            ) {
                computeChargeCostUseCase(
                    energyKwh = entity.energyAddedKwh ?: return@forEach,
                    start = entity.startTime,
                    end = entity.endTime,
                    settings = settings,
                )
            } else {
                entity.costEur
            }
            if (category == null && updatedCost == entity.costEur) return@forEach
            chargeDao.upsert(
                entity.copy(
                    locationType = updatedType,
                    locationName = updatedName,
                    costEur = updatedCost,
                    updatedAt = now,
                    isSynced = false,
                ),
            )
            changed = true
        }
        return changed
    }
}
