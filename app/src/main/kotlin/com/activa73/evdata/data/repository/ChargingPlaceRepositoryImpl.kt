package com.activa73.evdata.data.repository

import com.activa73.evdata.data.local.dao.ChargingPlaceDao
import com.activa73.evdata.data.mapper.toDomain
import com.activa73.evdata.data.mapper.toEntity
import com.activa73.evdata.domain.model.ChargeLocation
import com.activa73.evdata.domain.model.ChargingPlace
import com.activa73.evdata.domain.repository.ChargingPlaceRepository
import com.activa73.evdata.domain.util.Geo
import java.util.UUID
import javax.inject.Inject

class ChargingPlaceRepositoryImpl @Inject constructor(
    private val dao: ChargingPlaceDao,
) : ChargingPlaceRepository {

    override suspend fun findOrCreate(
        latitude: Double,
        longitude: Double,
        defaultType: ChargeLocation,
    ): ChargingPlace {
        val nearby = dao.findAll()
            .map { it.toDomain() }
            .map { it to Geo.distanceMeters(latitude, longitude, it.latitude, it.longitude) }
            .filter { (_, distance) -> distance <= ChargingPlaceRepository.MATCH_RADIUS_M }
        val nearest = nearby.minWithOrNull(
            compareBy<Pair<ChargingPlace, Double>>(
                { (place, _) ->
                    ChargeCategoryPolicy.categoryOf(place.locationType, place.name) == null
                },
                { (_, distance) -> distance },
                { (place, _) -> place.id },
            ),
        )?.first
        if (nearest != null) return nearest

        val place = ChargingPlace(
            id = UUID.randomUUID().toString(),
            name = defaultType.takeIf { it != ChargeLocation.EXTERIEUR }?.name,
            latitude = latitude,
            longitude = longitude,
            locationType = defaultType,
        )
        dao.upsert(place.toEntity())
        return place
    }

    override suspend fun updateCategory(id: String, name: String?, locationType: ChargeLocation) {
        dao.updateCategory(id, name, locationType)
    }

}
