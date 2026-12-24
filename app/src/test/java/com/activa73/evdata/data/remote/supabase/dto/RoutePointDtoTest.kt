package com.activa73.evdata.data.remote.supabase.dto

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutePointDtoTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `serializes to a bare six element array`() {
        val dto = RoutePointDto(listOf(48.85, 2.35, 50.0, 42.0, -12.5, 1_700_000_000.0))

        val encoded = json.encodeToString(dto)

        assertTrue(encoded.startsWith("["))
        assertTrue(encoded.endsWith("]"))
        assertEquals(RoutePointDto.ARITY - 1, encoded.count { it == ',' })
    }

    @Test
    fun `round trip preserves values`() {
        val dto = RoutePointDto(listOf(1.0, 2.0, 3.0, 4.0, 5.0, 6.0))

        val decoded = json.decodeFromString<RoutePointDto>(json.encodeToString(dto))

        assertEquals(dto.values, decoded.values)
    }

    @Test
    fun `wrong arity is rejected`() {
        val result = runCatching { RoutePointDto(listOf(1.0, 2.0)) }

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
    }
}
