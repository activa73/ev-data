package com.activa73.evdata.data.remote.supabase.dto

import com.activa73.evdata.domain.model.TripPoint
import kotlinx.datetime.Instant
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/** [lat, lng, alt, spd, pwr, ts] : ordre figé, arity vérifiée à la construction. */
@Serializable(with = RoutePointDtoSerializer::class)
data class RoutePointDto(val values: List<Double>) {
    init {
        require(values.size == ARITY) {
            "RoutePointDto attend $ARITY valeurs [lat, lng, alt, spd, pwr, ts], reçu ${values.size}"
        }
    }

    operator fun get(index: Int): Double = values[index]

    companion object {
        const val ARITY = 6

        fun from(point: TripPoint): RoutePointDto = RoutePointDto(
            listOf(
                point.latitude,
                point.longitude,
                point.altitudeMeters ?: 0.0,
                point.speedKmh,
                point.powerKw ?: 0.0,
                point.timestamp.toEpochMilliseconds() / 1_000.0,
            ),
        )

        fun toDomain(dto: RoutePointDto): TripPoint = TripPoint(
            sequence = 0,
            latitude = dto[0],
            longitude = dto[1],
            altitudeMeters = dto[2],
            speedKmh = dto[3],
            powerKw = dto[4],
            timestamp = Instant.fromEpochMilliseconds((dto[5] * 1_000).toLong()),
        )
    }
}

object RoutePointDtoSerializer : KSerializer<RoutePointDto> {
    private val delegate = ListSerializer(Double.serializer())

    override val descriptor: SerialDescriptor = delegate.descriptor

    override fun serialize(encoder: Encoder, value: RoutePointDto) {
        encoder.encodeSerializableValue(delegate, value.values)
    }

    override fun deserialize(decoder: Decoder): RoutePointDto =
        RoutePointDto(decoder.decodeSerializableValue(delegate))
}
