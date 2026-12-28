package com.activa73.evdata.data.repository

import androidx.room.withTransaction
import com.activa73.evdata.BuildConfig
import com.activa73.evdata.data.backup.BackupCodec
import com.activa73.evdata.data.backup.BackupEnvelope
import com.activa73.evdata.data.backup.toBackup
import com.activa73.evdata.data.backup.toEntity
import com.activa73.evdata.data.backup.toPointEntities
import com.activa73.evdata.data.backup.toUserSettings
import com.activa73.evdata.data.local.dao.ChargeDao
import com.activa73.evdata.data.local.dao.ChargeSampleDao
import com.activa73.evdata.data.local.dao.ChargingPlaceDao
import com.activa73.evdata.data.local.dao.TripDao
import com.activa73.evdata.data.local.dao.TripPointDao
import com.activa73.evdata.data.local.db.AppDatabase
import com.activa73.evdata.domain.model.BackupExport
import com.activa73.evdata.domain.model.BackupOverview
import com.activa73.evdata.domain.model.RestoreMode
import com.activa73.evdata.domain.model.RestoreResult
import com.activa73.evdata.domain.repository.BackupRepository
import com.activa73.evdata.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.datetime.Clock
import javax.inject.Inject

class BackupRepositoryImpl @Inject constructor(
    private val database: AppDatabase,
    private val tripDao: TripDao,
    private val tripPointDao: TripPointDao,
    private val chargeDao: ChargeDao,
    private val chargeSampleDao: ChargeSampleDao,
    private val chargingPlaceDao: ChargingPlaceDao,
    private val settingsRepository: SettingsRepository,
) : BackupRepository {

    override suspend fun exportBackup(): BackupExport {
        val trips = tripDao.findAllNotDeleted()
            .filter { it.duplicateOf == null }
            .map { entity ->
                entity.toBackup(tripPointDao.findByTripId(entity.id))
            }
        val charges = chargeDao.findAllNotDeleted()
            .filter { it.duplicateOf == null }
            .map { it.toBackup() }
        val exportedChargeIds = charges.map { it.id }.toSet()
        val samples = chargeSampleDao.findAll()
            .filter { it.chargeId in exportedChargeIds }
            .map { it.toBackup() }
        val places = chargingPlaceDao.findAll().map { it.toBackup() }
        val settings = settingsRepository.settings.first().toBackup()
        val envelope = BackupEnvelope(
            schemaVersion = BackupCodec.CURRENT_SCHEMA_VERSION,
            exportedAt = Clock.System.now().toString(),
            appVersion = BuildConfig.VERSION_NAME,
            trips = trips,
            charges = charges,
            chargeSamples = samples,
            chargingPlaces = places,
            settings = settings,
        )
        val json = BackupCodec.encode(envelope)
        return BackupExport(json = json, overview = envelope.toOverview())
    }

    override suspend fun inspectBackup(json: String): BackupOverview =
        BackupCodec.decode(json).toOverview()

    override suspend fun restoreBackup(json: String, mode: RestoreMode): RestoreResult {
        val envelope = BackupCodec.decode(json)
        val parsedSettings = envelope.settings?.toUserSettings()
        val backupTrips = envelope.trips.map { trip ->
            trip.toEntity() to trip.toPointEntities()
        }
        val backupCharges = envelope.charges.map { it.toEntity() }
        val backupSamples = envelope.chargeSamples.map { it.toEntity() }
        val backupPlaces = envelope.chargingPlaces.map { it.toEntity() }

        var tripsAdded = 0
        var tripsUpdated = 0
        var tripsSkipped = 0
        var chargesAdded = 0
        var chargesUpdated = 0
        var chargesSkipped = 0
        var placesRestored = 0
        var pointsRestored = 0

        database.withTransaction {
            if (mode == RestoreMode.REPLACE) {
                tripPointDao.deleteAll()
                tripDao.deleteAll()
                chargeSampleDao.deleteAll()
                chargeDao.deleteAll()
                chargingPlaceDao.deleteAll()
            }

            backupTrips.forEach { (incoming, points) ->
                val local = if (mode == RestoreMode.MERGE) tripDao.findById(incoming.id) else null
                val apply = mode == RestoreMode.REPLACE ||
                    SyncMergePolicy.shouldApplyRemote(local?.updatedAt, incoming.updatedAt)
                if (!apply) {
                    tripsSkipped++
                    return@forEach
                }
                if (local == null) tripsAdded++ else tripsUpdated++
                tripDao.upsert(incoming)
                tripPointDao.deleteByTripId(incoming.id)
                if (points.isNotEmpty()) tripPointDao.insertAll(points)
                pointsRestored += points.size
            }

            backupCharges.forEach { incoming ->
                val local = if (mode == RestoreMode.MERGE) chargeDao.findById(incoming.id) else null
                val apply = mode == RestoreMode.REPLACE ||
                    SyncMergePolicy.shouldApplyRemote(local?.updatedAt, incoming.updatedAt)
                if (!apply) {
                    chargesSkipped++
                    return@forEach
                }
                if (local == null) chargesAdded++ else chargesUpdated++
                chargeDao.upsert(incoming)
            }

            backupPlaces.forEach { place ->
                chargingPlaceDao.upsert(place)
                placesRestored++
            }

            backupSamples.forEach { sample ->
                chargeSampleDao.upsert(sample)
            }
        }

        var settingsRestored = false
        parsedSettings?.let { restored ->
            settingsRepository.setActiveProfile(restored.activeProfile)
            settingsRepository.setTelemetrySource(restored.telemetrySource)
            settingsRepository.setBluetoothMacAddress(restored.bluetoothMacAddress)
            settingsRepository.setInterfaceColor(restored.interfaceColor)
            settingsRepository.setDriverName(restored.driverName)
            settingsRepository.setElectricityTariffSettings(
                type = restored.tariffType,
                standardEurPerKwh = restored.tariffStandardEurPerKwh,
                hcEurPerKwh = restored.tariffHcEurPerKwh,
                hpEurPerKwh = restored.tariffHpEurPerKwh,
                hcRanges = restored.hcRanges,
            )
            settingsRepository.setThermalComparisonSettings(
                consumptionL100 = restored.thermalConsumptionL100,
                fuelEurPerL = restored.thermalFuelEurPerL,
            )
            settingsRepository.setIdleTimeoutMin(restored.idleTimeoutMin)
            settingsRepository.setNotificationSettings(
                notifyChargeComplete = restored.notifyChargeComplete,
                notifyLowBattery = restored.notifyLowBattery,
                lowBatteryThresholdPct = restored.lowBatteryThresholdPct,
                notifyPlugReminder = restored.notifyPlugReminder,
                plugReminderHour = restored.plugReminderHour,
                plugReminderMinute = restored.plugReminderMinute,
            )
            settingsRepository.setHomeLocation(restored.homeLatitude, restored.homeLongitude)
            settingsRepository.setObdEnabled(restored.obdEnabled)
            settingsRepository.setObdDeviceMacAddress(restored.obdDeviceMacAddress)
            settingsRestored = true
        }

        return RestoreResult(
            tripsAdded = tripsAdded,
            tripsUpdated = tripsUpdated,
            tripsSkipped = tripsSkipped,
            chargesAdded = chargesAdded,
            chargesUpdated = chargesUpdated,
            chargesSkipped = chargesSkipped,
            placesRestored = placesRestored,
            pointsRestored = pointsRestored,
            chargeSamplesRestored = backupSamples.size,
            settingsRestored = settingsRestored,
        )
    }

    private fun BackupEnvelope.toOverview(): BackupOverview = BackupOverview(
        schemaVersion = schemaVersion,
        exportedAt = exportedAt,
        tripCount = trips.size,
        chargeCount = charges.size,
        pointCount = trips.sumOf { it.points.size },
        placeCount = chargingPlaces.size,
        chargeSampleCount = chargeSamples.size,
    )
}
