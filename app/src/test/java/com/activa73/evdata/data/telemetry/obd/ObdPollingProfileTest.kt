package com.activa73.evdata.data.telemetry.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ObdPollingProfileTest {

    private val wakeDid = ObdDid(ObdEcu.DA, 0x012C)
    private val productionProfiles = listOf(
        ObdPollingProfileId.DRIVE_FAST,
        ObdPollingProfileId.DRIVE_SLOW,
        ObdPollingProfileId.CHARGE,
    )

    @Test
    fun `tous les profils incluent le reveil en tete et sont groupes par ecu`() {
        for (id in ObdPollingProfileId.entries) {
            val profile = ObdPollingProfiles.build(id)
            assertTrue("$id doit contenir ${wakeDid}", profile.pids.any { it.key == wakeDid })
            assertEquals("$id doit commencer par ${wakeDid}", wakeDid, profile.pids.first().key)
            assertEquals(ObdEcu.DA, profile.groups.first().ecu)
            assertEquals(profile.pids.size, profile.pids.map { it.key }.distinct().size)

            // Groupes : un seul par ECU, non vides, concaténation = liste des pids.
            assertEquals(
                profile.groups.size,
                profile.groups.map { it.ecu }.distinct().size,
            )
            assertTrue(profile.groups.all { it.pids.isNotEmpty() })
            assertEquals(
                profile.pids.map { it.key },
                profile.groups.flatMap { group -> group.pids.map { it.key } },
            )
            for (group in profile.groups) {
                assertEquals(group.pids, profile.groupFor(group.ecu)?.pids)
                assertTrue(group.pids.all { it.ecu == group.ecu })
            }
            assertNull(profile.groupFor(ObdEcu.DF))

            assertTrue(profile.pids.none { ObdPrivacyPolicy.isBlocked(it.did) })
        }
    }

    @Test
    fun `profils de production sans did probable ni diagnostic`() {
        for (id in productionProfiles) {
            val profile = ObdPollingProfiles.build(id)
            assertTrue(
                "$id ne doit contenir aucun DID probable",
                profile.pids.none { it.status == ObdPidStatus.PROBABLE },
            )
            assertTrue(
                "$id ne doit contenir aucun DID diag-only",
                profile.pids.none { pid ->
                    pid.pollGroups == setOf(ObdPollGroup.DIAG_ONLY) &&
                        ObdPollGroup.WAKE !in pid.pollGroups
                },
            )
            assertFalse(profile.pids.any { it.key == ObdDid(ObdEcu.DA, 0x3048) })
            assertFalse(profile.pids.any { it.key == ObdDid(ObdEcu.DB, 0x91CF) })
            assertFalse(profile.pids.any { it.key == ObdDid(ObdEcu.DB, 0x9003) })
        }
    }

    @Test
    fun `contenus cles des profils`() {
        val fast = ObdPollingProfiles.build(ObdPollingProfileId.DRIVE_FAST)
        assertTrue(fast.pids.any { it.key == ObdDid(ObdEcu.DA, 0x01F0) })
        assertTrue(fast.pids.any { it.key == ObdDid(ObdEcu.DB, 0x9284) })
        assertTrue(fast.pids.any { it.key == ObdDid(ObdEcu.DB, 0x9002) })
        assertFalse(fast.pids.any { it.key == ObdDid(ObdEcu.DB, 0x925F) })

        val slow = ObdPollingProfiles.build(ObdPollingProfileId.DRIVE_SLOW)
        assertTrue(slow.pids.any { it.key == ObdDid(ObdEcu.DB, 0x925F) })
        assertTrue(slow.pids.any { it.key == ObdDid(ObdEcu.TWO_D, 0x4B04) })
        assertTrue(slow.pids.any { it.key == ObdDid(ObdEcu.DB, 0x9007) })
        assertFalse(slow.pids.any { it.key == ObdDid(ObdEcu.DB, 0x9284) })

        val charge = ObdPollingProfiles.build(ObdPollingProfileId.CHARGE)
        assertTrue(charge.pids.any { it.key == ObdDid(ObdEcu.DA, 0xF4B3) })
        assertTrue(charge.pids.any { it.key == ObdDid(ObdEcu.DA, 0x305A) })
        assertTrue(charge.pids.any { it.key == ObdDid(ObdEcu.DB, 0x9018) })
        assertTrue(charge.pids.any { it.key == ObdDid(ObdEcu.DD, 0x5000) })
        assertTrue(charge.pids.none { it.ecu == ObdEcu.TWO_D })

        val diag = ObdPollingProfiles.build(ObdPollingProfileId.DIAG_ALL)
        assertEquals(ObdPidRegistry.pids.size, diag.pids.size)
        assertTrue(diag.pids.any { it.key == ObdDid(ObdEcu.DA, 0x3048) })
        assertTrue(diag.pids.any { it.key == ObdDid(ObdEcu.DB, 0x91CF) })
        assertTrue(diag.pids.any { it.key == ObdDid(ObdEcu.DB, 0x9003) })
        assertNotNull(diag.groupFor(ObdEcu.TWO_D))
    }
}
