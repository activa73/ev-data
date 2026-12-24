package com.activa73.evdata.data.remote.supabase.dto

import com.activa73.evdata.domain.model.ChargeLocation
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RemoteEntityMappersTest {

    @Test
    fun `parse les horodatages Supabase avec Z et offset`() {
        val expected = Instant.fromEpochMilliseconds(1_798_106_800_123)
        assertEquals(expected, parseRemoteInstant("2026-12-24T10:06:40.123Z"))
        assertEquals(expected, parseRemoteInstant("2026-12-24T10:06:40.123+00:00"))
        assertNull(parseRemoteInstant(null))
        assertNull(parseRemoteInstant(""))
        assertNull(parseRemoteInstant("invalide"))
    }

    @Test
    fun `reconstruit le type de recharge depuis le nom historique`() {
        assertEquals(ChargeLocation.DOMICILE, chargeLocationFromName("domicile"))
        assertEquals(ChargeLocation.TRAVAIL, chargeLocationFromName("TRAVAIL"))
        assertEquals(ChargeLocation.EXTERIEUR, chargeLocationFromName("Borne Leclerc"))
        assertEquals(ChargeLocation.EXTERIEUR, chargeLocationFromName(null))
    }
}
