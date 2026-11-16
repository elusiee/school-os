package com.empuci.schoolmgt.feature.support

import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SupportDataTest {
    private val id = "11111111-1111-1111-1111-111111111111"

    @Test
    fun decodesTicketAndHidesInternalNotes() {
        val raw = """{"id":"$id","ticketNumber":"T-1001","subject":"Cannot log in","description":"Error","category":"ACCOUNT_ACCESS","priority":"HIGH","status":"RESOLVED",
            "messages":[{"id":"a","senderType":"PLATFORM_ADMIN","sender":{"name":"Sam"},"message":"Try again","internal":false},{"id":"b","senderType":"PLATFORM_ADMIN","message":"staff only","internal":true}],
            "attachments":[{"id":"$id","fileName":"shot.png","contentType":"image/png","fileSize":2048}],"history":[{"action":"CREATED"}]}"""
        val detail = decodeTicketDetail(raw)
        assertEquals("T-1001", detail.summary.number)
        assertTrue(detail.summary.canReopen && detail.summary.canReply)
        assertEquals(1, detail.messages.size)
        assertTrue(detail.messages.single().fromSupport)
        assertEquals("shot.png", detail.attachments.single().fileName)
    }

    @Test
    fun decodesPagedTickets() {
        val page = decodeTicketPage("""{"content":[{"id":"$id","status":"OPEN"}],"page":{"number":0,"totalPages":3}}""", 0)
        assertEquals(1, page.rows.size)
        assertTrue(page.more)
    }

    @Test
    fun createBodyValidates() {
        assertFailsWith<IllegalArgumentException> { createTicketBody("", "text", "OTHER", null) }
        assertFailsWith<IllegalArgumentException> { createTicketBody("Subject", "text", "NOT_A_CATEGORY", null) }
        val body = createTicketBody(" Subject ", " Details ", "BILLING", null)
        assertEquals("Subject", body["subject"]!!.jsonPrimitive.content)
        assertNull(body["branchId"])
    }

    @Test
    fun replyReopenAndFileNamesValidate() {
        assertFailsWith<IllegalArgumentException> { ticketReplyBody("  ") }
        assertFailsWith<IllegalArgumentException> { ticketReopenBody("") }
        assertEquals("shot 1.png", safeAttachmentName("C:\\pics\\shot 1.png"))
        assertFailsWith<IllegalArgumentException> { safeAttachmentName("bad<name>.png") }
        assertFalse(decodeTicketSummary(kotlinx.serialization.json.Json.parseToJsonElement("""{"id":"$id","status":"CLOSED"}""") as kotlinx.serialization.json.JsonObject).canReply)
    }
}
