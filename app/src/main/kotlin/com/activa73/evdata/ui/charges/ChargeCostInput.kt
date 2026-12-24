package com.activa73.evdata.ui.charges

internal fun parseChargeCostInput(input: String): Double? =
    input.trim()
        .replace(',', '.')
        .toDoubleOrNull()
        ?.takeIf { it.isFinite() && it >= 0.0 }
