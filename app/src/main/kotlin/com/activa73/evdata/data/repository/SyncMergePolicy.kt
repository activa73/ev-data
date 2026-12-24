package com.activa73.evdata.data.repository

import kotlinx.datetime.Instant

/** Résolution de conflit « dernière modification gagne » basée sur `updatedAt`. */
internal object SyncMergePolicy {
    fun shouldApplyRemote(localUpdatedAt: Instant?, remoteUpdatedAt: Instant): Boolean =
        localUpdatedAt == null || remoteUpdatedAt > localUpdatedAt
}
