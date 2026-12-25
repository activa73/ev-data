package com.activa73.evdata.ui.common

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle

/**
 * Affiche `début → fin`. Tant que la charge est en cours et que la cible SOC est connue,
 * la valeur cible provisoire est affichée en italique ; une fois terminée, la valeur réelle
 * remplace la cible en style normal.
 */
internal fun socTransitionText(
    startPct: Int?,
    endPct: Int?,
    provisionalEndPct: Int? = null,
): AnnotatedString = buildAnnotatedString {
    append("${startPct ?: "—"} % → ")
    if (provisionalEndPct != null) {
        pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
        append("$provisionalEndPct %")
        pop()
    } else {
        append(endPct?.let { "$it %" } ?: "— %")
    }
}
