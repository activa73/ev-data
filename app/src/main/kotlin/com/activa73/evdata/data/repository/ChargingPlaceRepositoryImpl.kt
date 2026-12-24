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
        val nearest = dao.findAll()
            .map { it.toDomain() }
            .minByOrNull { Geo.distanceMeters(latitude, longitude, it.latitude, it.longitude) }

        if (nearest != null &&
            Geo.distanceMeters(latitude, longitude, nearest.latitude, nearest.longitude) <=
            ChargingPlaceRepository.MATCH_RADIUS_M
        ) {
            return nearest
        }

        val place = ChargingPlace(
            id = UUID.randomUUID().toString(),
            name = null,
            latitude = latitude,
            longitude = longitude,
            locationType = defaultType,
        )
        dao.upsert(place.toEntity())
        return place
    }

    override suspend fun rename(id: String, name: String?) {
        dao.rename(id, name?.trim()?.takeIf { it.isNotBlank() })
    }

}
