package com.activa73.evdata.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.activa73.evdata.ui.theme.R5Green
import com.activa73.evdata.ui.theme.R5Orange

/** Petite pastille d'état de synchronisation : vert synchronisé, orange en attente. */
@Composable
fun SyncStatusDot(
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
