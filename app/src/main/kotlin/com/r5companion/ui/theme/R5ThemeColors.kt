package com.r5companion.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.r5companion.domain.model.InterfaceColor

private data class AccentRoles(
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
)

private data class R5Accent(
    val swatch: Color,
    val light: AccentRoles,
    val dark: AccentRoles,
)

/**
 * Teintes d'accent dérivées des codes peinture Renault.
 * Les pastilles utilisent les équivalents sRGB documentés des peintures (Renault ne publie pas de RAL) :
 * EQJ #F2D935, DQL #A6C749, RRE #293F5E, QNC #EFECE2, GNE #252526, NNP #A3212D, KQG #51545A.
 */
private fun accentFor(color: InterfaceColor): R5Accent = when (color) {
    InterfaceColor.JAUNE_POP -> R5Accent(
        swatch = Color(0xFFF2D935),
        light = AccentRoles(
            primary = Color(0xFF6F5F00),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFF8E36F),
            onPrimaryContainer = Color(0xFF211B00),
        ),
        dark = AccentRoles(
            primary = Color(0xFFF2D935),
            onPrimary = Color(0xFF211B00),
            primaryContainer = Color(0xFF574A00),
            onPrimaryContainer = Color(0xFFF8E36F),
        ),
    )

    InterfaceColor.VERT_POP -> R5Accent(
        swatch = Color(0xFFA6C749),
        light = AccentRoles(
            primary = Color(0xFF4F6100),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFD3EE88),
            onPrimaryContainer = Color(0xFF171E00),
        ),
        dark = AccentRoles(
            primary = Color(0xFFB7D95B),
            onPrimary = Color(0xFF283500),
            primaryContainer = Color(0xFF3B4A00),
            onPrimaryContainer = Color(0xFFD3EE88),
        ),
    )

    InterfaceColor.BLEU_NOCTURNE -> R5Accent(
        swatch = Color(0xFF293F5E),
        light = AccentRoles(
            primary = Color(0xFF2A4468),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFD4E3FF),
            onPrimaryContainer = Color(0xFF001C3A),
        ),
        dark = AccentRoles(
            primary = Color(0xFFA9C7FF),
            onPrimary = Color(0xFF082A53),
            primaryContainer = Color(0xFF264670),
            onPrimaryContainer = Color(0xFFD4E3FF),
        ),
    )

    InterfaceColor.BLANC_NACRE -> R5Accent(
        swatch = Color(0xFFEFECE2),
        light = AccentRoles(
            primary = Color(0xFF68604F),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFEFE6D2),
            onPrimaryContainer = Color(0xFF221B0D),
        ),
        dark = AccentRoles(
            primary = Color(0xFFDDD3BC),
            onPrimary = Color(0xFF393121),
            primaryContainer = Color(0xFF514936),
            onPrimaryContainer = Color(0xFFF6EDD8),
        ),
    )

    InterfaceColor.NOIR_ETOILE -> R5Accent(
        swatch = Color(0xFF252526),
        light = AccentRoles(
            primary = Color(0xFF303032),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFE5E4E6),
            onPrimaryContainer = Color(0xFF1B1B1C),
        ),
        dark = AccentRoles(
            primary = Color(0xFFCBCBCD),
            onPrimary = Color(0xFF1E1E1F),
            primaryContainer = Color(0xFF48484A),
            onPrimaryContainer = Color(0xFFE5E4E6),
        ),
    )

    InterfaceColor.ROUGE_FLAMME -> R5Accent(
        swatch = Color(0xFFA3212D),
        light = AccentRoles(
            primary = Color(0xFF9E1F2A),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFFFDADB),
            onPrimaryContainer = Color(0xFF410006),
        ),
        dark = AccentRoles(
            primary = Color(0xFFFFB4B8),
            onPrimary = Color(0xFF690007),
            primaryContainer = Color(0xFF7E1620),
            onPrimaryContainer = Color(0xFFFFDADB),
        ),
    )

    InterfaceColor.GRIS_SCHISTE -> R5Accent(
        swatch = Color(0xFF51545A),
        light = AccentRoles(
            primary = Color(0xFF474C54),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFDCE1EA),
            onPrimaryContainer = Color(0xFF181C22),
        ),
        dark = AccentRoles(
            primary = Color(0xFFBFC6D0),
            onPrimary = Color(0xFF262B33),
            primaryContainer = Color(0xFF3A4049),
            onPrimaryContainer = Color(0xFFDCE1EA),
        ),
    )
}

/** Pastille affichée dans les réglages pour représenter le coloris R5. */
fun interfaceColorSwatch(color: InterfaceColor): Color = accentFor(color).swatch

/** Construit le schéma Material 3 en appliquant le coloris R5 aux rôles d'accent. */
fun colorSchemeFor(color: InterfaceColor, darkTheme: Boolean): ColorScheme {
    val accent = accentFor(color)
    val roles = if (darkTheme) accent.dark else accent.light
    val base = if (darkTheme) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = roles.primary,
        onPrimary = roles.onPrimary,
        primaryContainer = roles.primaryContainer,
        onPrimaryContainer = roles.onPrimaryContainer,
        secondary = roles.primary,
        onSecondary = roles.onPrimary,
        secondaryContainer = roles.primaryContainer,
        onSecondaryContainer = roles.onPrimaryContainer,
        tertiary = roles.primary,
        onTertiary = roles.onPrimary,
        tertiaryContainer = roles.primaryContainer,
        onTertiaryContainer = roles.onPrimaryContainer,
        inversePrimary = if (darkTheme) accent.light.primary else accent.dark.primary,
        surfaceTint = roles.primary,
    )
}
