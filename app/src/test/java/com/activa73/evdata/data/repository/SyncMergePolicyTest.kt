package com.activa73.evdata.data.repository

import kotlinx.datetime.Instant
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncMergePolicyTest {

    private fun instant(ms: Long) = Instant.fromEpochMilliseconds(ms)

    @Test
    fun `applique le distant quand la ligne locale est absente`() {
        assertTrue(SyncMergePolicy.shouldApplyRemote(null, instant(1_000)))
    }

    @Test
    fun `applique le distant quand il est plus recent`() {
        assertTrue(SyncMergePolicy.shouldApplyRemote(instant(1_000), instant(2_000)))
    }

    @Test
    fun `conserve le local quand il est aussi recent ou plus recent`() {
        assertFalse(SyncMergePolicy.shouldApplyRemote(instant(2_000), instant(2_000)))
        assertFalse(SyncMergePolicy.shouldApplyRemote(instant(3_000), instant(2_000)))
    }
}
