package com.ivor.ivormusic.data.youtube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InnerTubeErrorSummaryTest {

    @Test
    fun `google error envelope reads as status and message`() {
        val body = """{"error":{"code":400,"message":"Request contains an invalid argument.",""" +
            """"errors":[{"message":"Request contains an invalid argument.","domain":"global",""" +
            """"reason":"badRequest"}],"status":"INVALID_ARGUMENT"}}"""
        assertEquals(
            "INVALID_ARGUMENT: Request contains an invalid argument.",
            innerTubeErrorSummary(body)
        )
    }

    @Test
    fun `an envelope with only a status keeps the status`() {
        assertEquals(
            "FAILED_PRECONDITION",
            innerTubeErrorSummary("""{"error":{"code":400,"status":"FAILED_PRECONDITION"}}""")
        )
    }

    @Test
    fun `a non-json body is collapsed to one capped line`() {
        val summary = innerTubeErrorSummary("<html>\n  <body>" + "x".repeat(500) + "</body></html>")
        checkNotNull(summary)
        assertTrue(summary.startsWith("<html> <body>"))
        assertEquals(200, summary.length)
    }

    @Test
    fun `an empty body gives nothing to log`() {
        assertNull(innerTubeErrorSummary(null))
        assertNull(innerTubeErrorSummary("   "))
    }
}
