package com.activa73.evdata.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.activa73.evdata.ui.theme.R5Green
import com.activa73.evdata.ui.theme.R5Orange

/**
 * Petite pastille d'état de synchronisation : vert synchronisé, orange en attente.
 * En attente, une flèche circulaire cliquable devant la pastille relance la synchro.
 */
@Composable
fun SyncStatusDot(
    isSynced: Boolean,
    modifier: Modifier = Modifier,
    onSyncClick: (() -> Unit)? = null,
    isSyncing: Boolean = false,
) {
    if (isSynced || onSyncClick == null) {
        SyncDot(isSynced = isSynced, modifier = modifier)
        return
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (isSyncing) {
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                strokeWidth = 1.5.dp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            IconButton(
                onClick = onSyncClick,
                modifier = Modifier.size(26.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = "Relancer la synchronisation",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        SyncDot(isSynced = false)
    }
}

@Composable
private fun SyncDot(
    isSynced: Boolean,
    modifier: Modifier = Modifier,
) {
    val description = if (isSynced) "Synchronisé" else "En attente de synchronisation"
    Box(
        modifier = modifier
            .size(9.dp)
            .clip(CircleShape)
            .background(if (isSynced) R5Green else R5Orange)
            .semantics { contentDescription = description },
    )
}
