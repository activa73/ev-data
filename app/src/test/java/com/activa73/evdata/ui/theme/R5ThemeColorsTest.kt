package com.activa73.evdata.ui.theme

import androidx.compose.ui.graphics.Color
import com.activa73.evdata.domain.model.InterfaceColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class R5ThemeColorsTest {

    @Test
    fun `proposes only the seven official R5 E-Tech colors`() {
        assertEquals(
            listOf(
                "Jaune Pop",
                "Vert Pop",
                "Bleu Nocturne",
                "Blanc Nacré",
                "Noir Étoilé",
                "Rouge Flamme",
                "Gris Schiste",
            ),
            InterfaceColor.entries.map { it.label },
        )
    }

    @Test
    fun `buttons use the exact swatch color in light and dark themes`() {
        val lightPrimaries = InterfaceColor.entries.map { colorSchemeFor(it, darkTheme = false).primary }
        val darkPrimaries = InterfaceColor.entries.map { colorSchemeFor(it, darkTheme = true).primary }

        assertEquals(InterfaceColor.entries.size, lightPrimaries.distinct().size)
        assertEquals(InterfaceColor.entries.size, darkPrimaries.distinct().size)
        InterfaceColor.entries.forEach { color ->
            val light = colorSchemeFor(color, darkTheme = false)
            val dark = colorSchemeFor(color, darkTheme = true)
            val swatch = interfaceColorSwatch(color)
            assertEquals(swatch, light.primary)
            assertEquals(swatch, dark.primary)
            assertEquals(light.primary, light.secondary)
            assertEquals(light.primaryContainer, light.tertiaryContainer)
            assertNotEquals(light.onPrimary, light.primary)
            assertTrue(swatch.alpha == 1f)
        }
    }

    @Test
    fun `default color is an official R5 color`() {
        assertTrue(InterfaceColor.DEFAULT in InterfaceColor.entries)
    }

    @Test
    fun `swatches match the documented Renault paint codes`() {
        val expected = mapOf(
            InterfaceColor.JAUNE_POP to ("EQJ" to Color(0xFFF2D935)),
            InterfaceColor.VERT_POP to ("DQL" to Color(0xFFA6C749)),
            InterfaceColor.BLEU_NOCTURNE to ("RRE" to Color(0xFF293F5E)),
            InterfaceColor.BLANC_NACRE to ("QNC" to Color(0xFFEFECE2)),
            InterfaceColor.NOIR_ETOILE to ("GNE" to Color(0xFF252526)),
            InterfaceColor.ROUGE_FLAMME to ("NNP" to Color(0xFFA3212D)),
            InterfaceColor.GRIS_SCHISTE to ("KQG" to Color(0xFF51545A)),
        )
        assertEquals(InterfaceColor.entries.toSet(), expected.keys)
        expected.forEach { (color, value) ->
            assertEquals(value.first, color.paintCode)
            assertEquals(value.second, interfaceColorSwatch(color))
        }
    }
}
