package com.activa73.evdata.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RenaultCredentialsTest {

    @Test
    fun `defaults use FR country and EU endpoints`() {
        val credentials = RenaultCredentials()

        assertEquals("FR", credentials.country)
        assertEquals(RenaultCredentials.DEFAULT_GIGYA_URL, credentials.gigyaUrl)
        assertEquals(RenaultCredentials.DEFAULT_KAMEREON_URL, credentials.kamereonUrl)
        assertEquals(RenaultCredentials.DEFAULT_GIGYA_API_KEY, credentials.gigyaApiKey)
        assertEquals(RenaultCredentials.DEFAULT_KAMEREON_API_KEY, credentials.kamereonApiKey)
        assertFalse(credentials.isConfigured)
    }

    @Test
    fun `normalize trims values and fills blank defaults`() {
        val credentials = RenaultCredentials(
            email = "  user@example.com ",
            password = "secret",
            gigyaApiKey = " gigya-key ",
            kamereonApiKey = " kamereon-key ",
            country = " ",
            gigyaUrl = "https://gigya.example.com/ ",
            kamereonUrl = " ",
        ).normalized()

        assertEquals("user@example.com", credentials.email)
        assertEquals("secret", credentials.password)
        assertEquals("gigya-key", credentials.gigyaApiKey)
        assertEquals("kamereon-key", credentials.kamereonApiKey)
        assertEquals("FR", credentials.country)
        assertEquals("https://gigya.example.com", credentials.gigyaUrl)
        assertEquals(RenaultCredentials.DEFAULT_KAMEREON_URL, credentials.kamereonUrl)
        assertTrue(credentials.isConfigured)
    }

    @Test
    fun `incomplete credentials are not configured`() {
        assertFalse(RenaultCredentials(email = "a@b.c").isConfigured)
        assertFalse(
            RenaultCredentials(
                email = "a@b.c",
                password = "p",
                gigyaApiKey = "g",
                kamereonApiKey = "",
            ).isConfigured,
        )
    }
}
