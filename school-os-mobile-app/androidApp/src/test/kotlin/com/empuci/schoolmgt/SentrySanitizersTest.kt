package com.empuci.schoolmgt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SentrySanitizersTest {
    @Test
    fun redactBearerMessage_redactsBearerTokens() {
        assertEquals("Bearer [REDACTED]", SentrySanitizers.redactBearerMessage("Bearer abc.def-ghi"))
        val out = SentrySanitizers.redactBearerMessage("header Bearer token123 end")
        assertEquals("header Bearer [REDACTED] end", out)
    }

    @Test
    fun redactBearerMessage_nullSafe() {
        assertNull(SentrySanitizers.redactBearerMessage(null))
    }

    @Test
    fun scrubHeaders_redactsSensitiveHeaders() {
        val headers = mutableMapOf(
            "Authorization" to "Bearer secret",
            "Cookie" to "session=abc",
            "Set-Cookie" to "x=y",
            "Content-Type" to "application/json"
        )
        SentrySanitizers.scrubHeaders(headers)
        assertEquals("[REDACTED]", headers["Authorization"])
        assertEquals("[REDACTED]", headers["Cookie"])
        assertEquals("[REDACTED]", headers["Set-Cookie"])
        assertEquals("application/json", headers["Content-Type"])
    }
}
