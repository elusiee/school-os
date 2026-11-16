package com.empuci.schoolmgt.feature.assets

import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AssetDataTest {
    private val id = "11111111-1111-1111-1111-111111111111"

    @Test
    fun decodesAssetPageAndFlagsImages() {
        val raw = """{"content":[{"id":"$id","name":"Crest","fileName":"crest.png","category":"LOGO","contentType":"image/png","sizeBytes":2048,"schoolLogo":true,"uploadedBy":{"name":"Ada"}},
            {"id":"22222222-2222-2222-2222-222222222222","fileName":"v.svg","contentType":"image/svg+xml","sizeBytes":10}],"page":{"number":0,"totalPages":2}}"""
        val page = decodeAssetPage(raw, 0)
        assertEquals(2, page.rows.size)
        assertTrue(page.rows[0].isImage && page.rows[0].schoolLogo)
        assertFalse(page.rows[1].isImage)
        assertEquals("Ada", page.rows[0].uploadedBy)
        assertTrue(page.more)
    }

    @Test
    fun decodesUsageAndBranding() {
        val usage = decodeUsage("""{"usedBytes":5242880,"limitBytes":104857600}""")
        assertEquals("5.0 MB", formatBytes(usage.usedBytes))
        assertTrue(usage.fraction in 0.04f..0.06f)
        assertNull(decodeBrandingLogo("""{"logo":null}"""))
        assertEquals("Crest", decodeBrandingLogo("""{"logo":{"id":"$id","name":"Crest"}}""")!!.name)
    }

    @Test
    fun logoBodyAndFileNamesValidate() {
        assertEquals(id, setLogoBody(id)["assetId"]!!.jsonPrimitive.content)
        assertFailsWith<IllegalArgumentException> { setLogoBody("not-an-id") }
        assertEquals("crest.png", safeAssetFileName("C:\\x\\crest.png"))
        assertFailsWith<IllegalArgumentException> { safeAssetFileName("bad<>.png") }
    }
}
