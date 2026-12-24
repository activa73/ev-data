package com.activa73.evdata.ui.settings

import java.util.Locale

internal fun parseTariffRate(raw: String): Double? =
    raw.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }

internal fun formatTariffRate(value: Double): String =
    String.format(Locale.FRENCH, "%.2f", value)
