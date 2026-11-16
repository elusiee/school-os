package com.empuci.schoolmgt.feature.legal

import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LegalDataTest {
    private val versionId = "11111111-1111-1111-1111-111111111111"

    @Test
    fun decodesDocumentsAndRequirements() {
        val docs = decodeLegalDocuments("""[{"key":"privacy-policy","title":"Privacy Policy","versionLabel":"2.1","effectiveDate":"2026-01-01","requiresAcceptance":true}]""")
        assertEquals("privacy-policy", docs.single().key)
        assertTrue(docs.single().requiresAcceptance)
        val reqs = decodeRequirements("""[{"documentKey":"privacy-policy","title":"Privacy Policy","versionId":"$versionId","accepted":false,"canAccept":true},
            {"documentKey":"terms","title":"Terms","versionId":"$versionId","accepted":true,"canAccept":true}]""")
        assertTrue(reqs[0].pending)
        assertFalse(reqs[1].pending)
    }

    @Test
    fun decodesAcceptancePageAndReceipt() {
        val page = decodeAcceptancePage("""{"content":[{"id":"$versionId","title":"Terms","versionLabel":"1.0","scope":"USER","acceptedAt":"2026-02-01T10:00:00Z"}],"page":{"number":0,"totalPages":2}}""", 0)
        assertEquals("Terms", page.rows.single().title)
        assertTrue(page.more)
        val receipt = decodeReceipt("""{"reference":"DR-100","dueAt":"2026-03-01T00:00:00Z","message":"Received"}""")
        assertEquals("DR-100", receipt.reference)
    }

    @Test
    fun requestBodiesValidate() {
        assertEquals(versionId, acceptBody(versionId)["versionId"]!!.jsonPrimitive.content)
        assertFailsWith<IllegalArgumentException> { acceptBody("nope") }
        assertFailsWith<IllegalArgumentException> { ownRequestBody("BOGUS", null, "") }
        val own = ownRequestBody("ACCESS", "PARENT", " please ")
        assertEquals("please", own["details"]!!.jsonPrimitive.content)
        assertFailsWith<IllegalArgumentException> { publicRequestBody("A", "a@b.co", "", "", "PARENT", "ACCESS", "") }
        assertFailsWith<IllegalArgumentException> { publicRequestBody("Ada Obi", "not-an-email", "", "", "PARENT", "ACCESS", "") }
        val pub = publicRequestBody("Ada Obi", "ada@example.com", "", "", "PARENT", "DELETION", "")
        assertEquals("DELETION", pub["requestType"]!!.jsonPrimitive.content)
        assertNull(pub["phone"])
    }

    @Test
    fun plainTextStripsMarkupAndHeadings() {
        assertEquals("Title\nOne & two", legalPlainText("HTML", "<h1>Title</h1><p>One &amp; two</p>"))
        assertEquals("Heading\nBold text", legalPlainText("MARKDOWN", "# Heading\n**Bold** text"))
    }
}
