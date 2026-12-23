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

private fun accentFor(color: InterfaceColor): R5Accent = when (color) {
    InterfaceColor.JAUNE_POP -> R5Accent(
        swatch = Color(0xFFF4D11D),
        light = AccentRoles(
            primary = Color(0xFF7A6600),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFF8E36F),
            onPrimaryContainer = Color(0xFF211B00),
        ),
        dark = AccentRoles(
            primary = Color(0xFFF4D11D),
            onPrimary = Color(0xFF211B00),
            primaryContainer = Color(0xFF574A00),
            onPrimaryContainer = Color(0xFFF8E36F),
        ),
    )

    InterfaceColor.VERT_POP -> R5Accent(
        swatch = Color(0xFF00A65A),
        light = AccentRoles(
            primary = Color(0xFF00743F),
            onPrimary = Color.White,
            primaryContainer = Color(0xFF9BF6C1),
            onPrimaryContainer = Color(0xFF002111),
        ),
        dark = AccentRoles(
            primary = Color(0xFF62DC9B),
            onPrimary = Color(0xFF00391D),
            primaryContainer = Color(0xFF00522B),
            onPrimaryContainer = Color(0xFF9BF6C1),
        ),
    )

    InterfaceColor.BLEU_NOCTURNE -> R5Accent(
        swatch = Color(0xFF1F3558),
        light = AccentRoles(
            primary = Color(0xFF1E3A63),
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
        swatch = Color(0xFFEFEBDF),
        light = AccentRoles(
            primary = Color(0xFF6A6252),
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
        swatch = Color(0xFF1A1A1A),
        light = AccentRoles(
            primary = Color(0xFF2E2E2E),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFE4E4E4),
            onPrimaryContainer = Color(0xFF1A1A1A),
        ),
        dark = AccentRoles(
            primary = Color(0xFFCACACA),
            onPrimary = Color(0xFF1A1A1A),
            primaryContainer = Color(0xFF484848),
            onPrimaryContainer = Color(0xFFE4E4E4),
        ),
    )

    InterfaceColor.ROUGE_FLAMME -> R5Accent(
        swatch = Color(0xFFD22B22),
        light = AccentRoles(
            primary = Color(0xFFA3201A),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFFFDAD5),
            onPrimaryContainer = Color(0xFF410001),
        ),
        dark = AccentRoles(
            primary = Color(0xFFFFB4AB),
            onPrimary = Color(0xFF690002),
            primaryContainer = Color(0xFF8C1410),
            onPrimaryContainer = Color(0xFFFFDAD5),
        ),
    )

    InterfaceColor.GRIS_SCHISTE -> R5Accent(
        swatch = Color(0xFF6C7276),
        light = AccentRoles(
            primary = Color(0xFF475257),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFD9E2E6),
            onPrimaryContainer = Color(0xFF192124),
        ),
        dark = AccentRoles(
            primary = Color(0xFFB8C4CA),
            onPrimary = Color(0xFF232D32),
            primaryContainer = Color(0xFF3A464B),
            onPrimaryContainer = Color(0xFFD9E2E6),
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
