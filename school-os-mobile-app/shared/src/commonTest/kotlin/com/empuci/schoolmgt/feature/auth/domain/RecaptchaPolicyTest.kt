package com.empuci.schoolmgt.feature.auth.domain

import kotlin.test.*

class RecaptchaPolicyTest {
    @Test fun disabledNeedsNoKey() {
        assertNull(recaptchaSiteKeyForRequest(false, null))
        assertNull(recaptchaSiteKeyForRequest(false, ""))
        assertNull(recaptchaSiteKeyForRequest(false, "unused-site-key"))
        assertNull(recaptchaSiteKeyForRequest(false, "invalid key"))
    }
    @Test fun enabledUsesTheServerKey() {
        assertEquals("server-site-key_123", recaptchaSiteKeyForRequest(true, "server-site-key_123"))
        assertEquals("server-site-key_123", recaptchaSiteKeyForRequest(true, " server-site-key_123 "))
    }
    @Test fun enabledWithoutValidKeyFailsClosed() {
        for (key in listOf(null, "", "   ", "invalid key", "</script>")) {
            assertFailsWith<IllegalArgumentException> { recaptchaSiteKeyForRequest(true, key) }
        }
    }
}
