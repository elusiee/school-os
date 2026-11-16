package com.empuci.schoolmgt.feature.notifyadmin

import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class NotifyAdminDataTest {
    @Test
    fun decodesPagedAlerts() {
        val raw = """{"content":[{"id":"11111111-1111-1111-1111-111111111111","title":"Fees","message":"Due Friday","targetRole":"PARENT","read":false,"createdAt":"2026-11-01T08:00:00Z"}],"page":{"size":20,"number":0,"totalElements":40,"totalPages":2}}"""
        val page = decodeSentAlertPage(raw, 0)
        assertEquals(1, page.rows.size)
        assertEquals("PARENT", page.rows[0].targetRole)
        assertTrue(page.more)
    }

    @Test
    fun alertNeedsExactlyOneAudience() {
        assertFailsWith<IllegalArgumentException> { sendAlertBody("a", "b", null, null) }
        assertFailsWith<IllegalArgumentException> { sendAlertBody("a", "b", "user", "ROLE") }
        val body = sendAlertBody(" Title ", "Message", null, "PARENT")
        assertEquals("Title", body["title"]!!.jsonPrimitive.content)
        assertEquals("PARENT", body["targetRole"]!!.jsonPrimitive.content)
    }

    @Test
    fun settingsBodyValidatesGroup() {
        val body = saveSettingsBody("EMAIL", mapOf("host" to "smtp.example.com"))
        assertEquals("EMAIL", body["settingGroup"]!!.jsonPrimitive.content)
        assertFailsWith<IllegalArgumentException> { saveSettingsBody("bad group", mapOf("a" to "b")) }
        assertFailsWith<IllegalArgumentException> { saveSettingsBody("EMAIL", emptyMap()) }
    }
}
