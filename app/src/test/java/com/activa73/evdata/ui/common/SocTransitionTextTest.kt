package com.activa73.evdata.ui.common

import androidx.compose.ui.text.font.FontStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SocTransitionTextTest {

    @Test
    fun `affiche la cible provisoire en italique pendant la charge`() {
        val text = socTransitionText(startPct = 31, endPct = null, provisionalEndPct = 80)
        assertEquals("31 % → 80 %", text.text)
        val italic = text.spanStyles.firstOrNull { it.item.fontStyle == FontStyle.Italic }
        assertEquals("80 %", text.text.substring(italic!!.start, italic.end))
    }

    @Test
    fun `affiche la fin reelle en style normal une fois la charge terminee`() {
        val text = socTransitionText(startPct = 84, endPct = 100, provisionalEndPct = null)
        assertEquals("84 % → 100 %", text.text)
        assertTrue(text.spanStyles.isEmpty())
    }

    @Test
    fun `affiche un tiret quand la valeur est inconnue`() {
        val text = socTransitionText(startPct = 31, endPct = null, provisionalEndPct = null)
        assertEquals("31 % → — %", text.text)
        assertTrue(text.spanStyles.isEmpty())
        assertNull(text.spanStyles.firstOrNull())
    }
}
