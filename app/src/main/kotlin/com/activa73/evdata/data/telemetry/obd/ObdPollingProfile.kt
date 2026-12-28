package com.activa73.evdata.data.telemetry.obd

enum class ObdPollingProfileId { DRIVE_FAST, DRIVE_SLOW, CHARGE, DIAG_ALL }

/** Requêtes d'un même ECU, dans l'ordre où elles doivent être envoyées. */
data class ObdEcuRequestGroup(val ecu: ObdEcu, val pids: List<ObdPid>)

data class ObdPollingProfile(
    val id: ObdPollingProfileId,
    val groups: List<ObdEcuRequestGroup>,
) {
    val pids: List<ObdPid> = groups.flatMap { it.pids }

    fun groupFor(ecu: ObdEcu): ObdEcuRequestGroup? = groups.firstOrNull { it.ecu == ecu }
}

/**
 * Profils de polling groupés par ECU pour limiter les bascules coûteuses.
 * `WAKE` (`DA 012C`) est toujours inclus et placé en tête.
 * `DIAG_ALL` est réservé au diagnostic local et n'est jamais persistant.
 */
object ObdPollingProfiles {

    fun build(id: ObdPollingProfileId): ObdPollingProfile {
        val selected = when (id) {
            ObdPollingProfileId.DRIVE_FAST -> select(ObdPollGroup.DRIVE_FAST)
            ObdPollingProfileId.DRIVE_SLOW -> select(ObdPollGroup.DRIVE_SLOW)
            ObdPollingProfileId.CHARGE -> select(ObdPollGroup.CHARGE)
            ObdPollingProfileId.DIAG_ALL -> ObdPidRegistry.pids.filter { pid ->
                pid.status != ObdPidStatus.EXCLU &&
                    !ObdPrivacyPolicy.isBlocked(pid.did)
            }
        }
        val groups = selected
            .groupBy { it.ecu }
            .map { (ecu, pids) -> ObdEcuRequestGroup(ecu, pids) }
        return ObdPollingProfile(id, groups)
    }

    private fun select(group: ObdPollGroup): List<ObdPid> =
        ObdPidRegistry.pids.filter { pid ->
            pid.status != ObdPidStatus.EXCLU &&
                !ObdPrivacyPolicy.isBlocked(pid.did) &&
                (ObdPollGroup.WAKE in pid.pollGroups || group in pid.pollGroups)
        }
}
