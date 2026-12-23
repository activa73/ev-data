package com.r5companion.ui.theme

import com.r5companion.domain.model.InterfaceColor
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
    fun `each R5 color produces a distinct light and dark scheme`() {
        val lightPrimaries = InterfaceColor.entries.map { colorSchemeFor(it, darkTheme = false).primary }
        val darkPrimaries = InterfaceColor.entries.map { colorSchemeFor(it, darkTheme = true).primary }

        assertEquals(InterfaceColor.entries.size, lightPrimaries.distinct().size)
        assertEquals(InterfaceColor.entries.size, darkPrimaries.distinct().size)
        InterfaceColor.entries.forEach { color ->
            val light = colorSchemeFor(color, darkTheme = false)
            val dark = colorSchemeFor(color, darkTheme = true)
            assertEquals(light.primary, light.secondary)
            assertEquals(light.primaryContainer, light.tertiaryContainer)
            assertNotEquals(light.primary, dark.primary)
            assertTrue(interfaceColorSwatch(color).alpha == 1f)
        }
    }

    @Test
    fun `default color is an official R5 color`() {
        assertTrue(InterfaceColor.DEFAULT in InterfaceColor.entries)
    }
}
