package com.r5companion.data.repository

import com.r5companion.data.local.dao.ChargingPlaceDao
import com.r5companion.data.mapper.toDomain
import com.r5companion.data.mapper.toEntity
import com.r5companion.domain.model.ChargeLocation
import com.r5companion.domain.model.ChargingPlace
import com.r5companion.domain.repository.ChargingPlaceRepository
import com.r5companion.domain.util.Geo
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
