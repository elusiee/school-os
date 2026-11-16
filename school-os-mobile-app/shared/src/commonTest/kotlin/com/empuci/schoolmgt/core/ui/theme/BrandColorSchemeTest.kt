package com.empuci.schoolmgt.core.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BrandColorSchemeTest {
    private fun hex(value: String) = parseBrandColor(value)!!

    @Test
    fun parsesEveryColorFormatTheWebsiteMayStore() {
        assertEquals(Color(0xFF1E3A8A), hex("#1e3a8a"))
        assertEquals(Color(0xFF1E3A8A), hex("1E3A8A"))
        assertEquals(Color(0xFFFFAA00), hex("#fa0"))
        assertEquals(Color(0xFF112233), hex("#112233ff"))
        assertEquals(Color(0xFF0A141E), hex("rgb(10, 20, 30)"))
        assertNull(parseBrandColor("blue"))
        assertNull(parseBrandColor("#12345"))
        assertNull(parseBrandColor("rgb(300,0,0)"))
        assertEquals(Color(0xFF123456), schoolBrandColor("nonsense", Color(0xFF123456)))
    }

    @Test
    fun everyBrandPaletteKeepsTextReadableInBothModes() {
        val palettes = listOf(
            "#1e3a8a" to "#f1f5f9", "#ffd400" to "#ffffff", "#ffffff" to "#ffffff", "#000000" to "#000000",
            "#808080" to "#e0e0e0", "#ff0000" to "#fff0f0", "#00ff00" to "#101010", "#7c3aed" to "#fafafa"
        )
        for ((primary, background) in palettes) {
            val brand = SchoolBrandInputs(hex(primary), hex("#10b981"), hex("#f59e0b"), hex(background), hex("#0f172a"))
            for (dark in listOf(false, true)) {
                val s = schoolOSColorScheme(brand, dark)
                val label = "$primary/$background dark=$dark"
                val pairs = listOf(
                    s.onSurface to s.surface, s.onBackground to s.background, s.onSurfaceVariant to s.surface, s.onSurfaceVariant to s.background,
                    s.onPrimary to s.primary, s.onSecondary to s.secondary, s.onTertiary to s.tertiary,
                    s.onPrimaryContainer to s.primaryContainer, s.onSecondaryContainer to s.secondaryContainer, s.onTertiaryContainer to s.tertiaryContainer
                )
                pairs.forEachIndexed { i, (text, bg) -> assertTrue(contrastRatio(text, bg) >= 4.5f, "$label pair $i is ${contrastRatio(text, bg)}") }
                assertTrue(contrastRatio(s.primary, s.surface) >= 3f, "$label primary is not visible on the surface")
            }
        }
    }

    @Test
    fun brandColorsAreUsedNotReplacedByDefaults() {
        val brand = SchoolBrandInputs(hex("#0b6e4f"), hex("#d1495b"), hex("#edae49"), hex("#f4f1de"), hex("#14213d"))
        val light = schoolOSColorScheme(brand, false)
        assertEquals(hex("#0b6e4f"), light.primary)
        assertEquals(hex("#d1495b"), light.secondary)
        assertEquals(hex("#edae49"), light.tertiary)
        assertEquals(hex("#f4f1de"), light.background)
    }
}
