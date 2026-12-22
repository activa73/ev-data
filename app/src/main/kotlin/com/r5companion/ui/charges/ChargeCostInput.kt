package com.r5companion.ui.charges

internal fun parseChargeCostInput(input: String): Double? =
    input.trim()
        .replace(',', '.')
        .toDoubleOrNull()
        ?.takeIf { it.isFinite() && it >= 0.0 }
