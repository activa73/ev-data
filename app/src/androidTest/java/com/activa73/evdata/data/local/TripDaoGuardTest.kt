package com.activa73.evdata.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.activa73.evdata.data.local.db.AppDatabase
import com.activa73.evdata.data.local.entity.TripEntity
import com.activa73.evdata.data.local.entity.TripPointEntity
import com.activa73.evdata.data.repository.TripRepositoryImpl
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.Instant
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TripDaoGuardTest {

    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var repository: TripRepositoryImpl

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = TripRepositoryImpl(
            tripDao = database.tripDao(),
            pointDao = database.tripPointDao(),
            database = database,
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun activeTripCannotBeDeletedFromJournal() = runBlocking {
        database.tripDao().insert(trip("active", endTime = null))

        repository.deleteTrip("active")
        repository.deleteTrips(listOf("active"))

        val stored = database.tripDao().findById("active")
        assertNotNull(stored)
        assertNull(stored?.deletedAt)
    }

    @Test
    fun emptyActiveTripCanBeDiscardedInternally() = runBlocking {
        database.tripDao().insert(trip("empty", endTime = null))

        repository.discardEmptyActiveTrip("empty")

        assertNotNull(database.tripDao().findById("empty")?.deletedAt)
    }

    @Test
    fun activeTripWithPointsIsNotDiscardedAsEmpty() = runBlocking {
        database.tripDao().insert(trip("with-points", endTime = null))
        database.tripPointDao().insert(point("with-points"))

        repository.discardEmptyActiveTrip("with-points")

        assertNull(database.tripDao().findById("with-points")?.deletedAt)
        assertEquals(1, database.tripPointDao().countByTripId("with-points"))
    }

    @Test
    fun finishedTripsAreSoftDeletedInBatch() = runBlocking {
        database.tripDao().insert(trip("done-1", endTime = Instant.parse("2026-12-26T10:30:00Z")))
        database.tripDao().insert(trip("done-2", endTime = Instant.parse("2026-12-26T11:30:00Z")))

        repository.deleteTrips(listOf("done-1", "done-2"))

        assertNotNull(database.tripDao().findById("done-1")?.deletedAt)
        assertNotNull(database.tripDao().findById("done-2")?.deletedAt)
    }

    private fun trip(id: String, endTime: Instant?) = TripEntity(
        id = id,
        vehicleProfileId = "p1",
        vehicleProfileName = "R5 52 kWh",
        batteryCapacityKwh = 52.0,
        startTime = Instant.parse("2026-12-26T10:00:00Z"),
        endTime = endTime,
    )

    private fun point(tripId: String) = TripPointEntity(
        tripId = tripId,
        sequence = 0,
        latitude = 48.0,
        longitude = 2.0,
        speedKmh = 30.0,
        altitudeMeters = null,
        powerKw = null,
        timestamp = Instant.parse("2026-12-26T10:05:00Z"),
    )
}
