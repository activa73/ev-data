package com.activa73.evdata.data.telemetry.kamereon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KamereonDiagnosticSummaryTest {

    private fun endpoint(
        name: String,
        status: Int?,
        body: String? = null,
        error: String? = null,
    ) = KamereonEndpointDiagnostic(
        name = name,
        url = "https://example.test/$name",
        status = status,
        body = body,
        error = error,
    )

    @Test
    fun `summary counts ok endpoints and keeps error order`() {
        val summary = buildKamereonDiagnosticSummary(
            listOf(
                endpoint("battery", 200, "{}"),
                endpoint("alerts", 404, """{"type":"FUNCTIONAL","messages":[{"message":"The specified url does not exist"}]}"""),
                endpoint("cockpit", null, error = "ConnectTimeoutException: Request timeout"),
            ),
        )

        assertEquals(3, summary.totalCount)
        assertEquals(1, summary.okCount)
        assertEquals(listOf("alerts", "cockpit"), summary.issues.map { it.endpoint })
    }

    @Test
    fun `http errors are classified as renault unavailable with type and message`() {
        val summary = buildKamereonDiagnosticSummary(
            listOf(
                endpoint(
                    "alerts",
                    404,
                    """{"error_reference":"FUNCTIONAL","errors":[{"errorCode":"err.func.wired.not-found","errorMessage":"The specified url does not exist"}],"messages":[{"code":"err.func.wired.not-found","message":"The specified url does not exist"}],"type":"FUNCTIONAL"}""",
                ),
                endpoint(
                    "hvac-settings",
                    502,
                    """{"type":"TECHNICAL","messages":[{"code":"err.tech.vcps.ev.hvac-settings.error","message":"{\"errors\":[{\"errorCode\":\"1000.1072\",\"errorMessage\":\"Response failed\",\"errorType\":\"proxy timeout reached\"}]}"}]}""",
                ),
            ),
        )

        val alerts = summary.issues[0]
        assertEquals(KamereonDiagnosticIssueOrigin.RENAULT_UNAVAILABLE, alerts.origin)
        assertEquals(404, alerts.status)
        assertEquals("HTTP 404", alerts.httpLabel)
        assertEquals("FUNCTIONAL", alerts.type)
        assertEquals("The specified url does not exist", alerts.message)

        val hvac = summary.issues[1]
        assertEquals(KamereonDiagnosticIssueOrigin.RENAULT_UNAVAILABLE, hvac.origin)
        assertEquals(502, hvac.status)
        assertEquals("TECHNICAL", hvac.type)
        assertEquals("Response failed", hvac.message)
    }

    @Test
    fun `nested functional messages are flattened`() {
        val summary = buildKamereonDiagnosticSummary(
            listOf(
                endpoint(
                    "lock-status",
                    404,
                    """{"type":"FUNCTIONAL","messages":[{"code":"err.func.wired.notFound","message":"{\"errors\":[{\"errorCode\":404,\"errorMessage\":\"There is no data for this vin and uid\"}]}"}]}""",
                ),
                endpoint(
                    "notification-settings",
                    400,
                    """{"type":"FUNCTIONAL","messages":[{"message":"{\"errors\":[{\"errorCode\":\"400001\",\"errorMessage\":\"The vehicle does not have a GDC gateway\"}]}"}]}""",
                ),
            ),
        )

        assertEquals("There is no data for this vin and uid", summary.issues[0].message)
        assertEquals("The vehicle does not have a GDC gateway", summary.issues[1].message)
    }

    @Test
    fun `network and app failures are distinguished from renault errors`() {
        val summary = buildKamereonDiagnosticSummary(
            listOf(
                endpoint("vehicles", null, error = "ConnectTimeoutException: Request timeout"),
                endpoint("details", null, error = null),
            ),
        )

        val first = summary.issues[0]
        assertEquals(KamereonDiagnosticIssueOrigin.NETWORK_OR_APP, first.origin)
        assertNull(first.status)
        assertEquals("Aucune réponse", first.httpLabel)
        assertEquals("ConnectTimeoutException", first.type)
        assertEquals("Request timeout", first.message)

        val second = summary.issues[1]
        assertEquals(KamereonDiagnosticIssueOrigin.NETWORK_OR_APP, second.origin)
        assertNull(second.type)
        assertTrue(second.message?.isNotBlank() == true)
    }

    @Test
    fun `unparseable error body falls back to raw text`() {
        val summary = buildKamereonDiagnosticSummary(
            listOf(endpoint("charge-history", 500, "<html>gateway error</html>")),
        )

        val issue = summary.issues.single()
        assertEquals(KamereonDiagnosticIssueOrigin.RENAULT_UNAVAILABLE, issue.origin)
        assertNull(issue.type)
        assertEquals("<html>gateway error</html>", issue.message)
    }
}
