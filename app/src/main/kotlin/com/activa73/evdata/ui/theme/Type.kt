package com.activa73.evdata.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.activa73.evdata.R

/** Police d'affichage inspirée du « 5 » Renault : bloc incliné et stries horizontales. */
val R5DisplayFontFamily = FontFamily(
    Font(R.font.r5_connect_display, FontWeight.Normal),
)

private val BaseTypography = Typography()

val Typography = BaseTypography.copy(
    displayLarge = BaseTypography.displayLarge.copy(fontFamily = R5DisplayFontFamily),
    displayMedium = BaseTypography.displayMedium.copy(fontFamily = R5DisplayFontFamily),
    displaySmall = BaseTypography.displaySmall.copy(fontFamily = R5DisplayFontFamily),
    headlineLarge = BaseTypography.headlineLarge.copy(fontFamily = R5DisplayFontFamily),
    headlineMedium = BaseTypography.headlineMedium.copy(fontFamily = R5DisplayFontFamily),
    headlineSmall = BaseTypography.headlineSmall.copy(fontFamily = R5DisplayFontFamily),
    titleLarge = BaseTypography.titleLarge.copy(fontFamily = R5DisplayFontFamily),
)
