package com.empuci.schoolmgt.core.network

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class SchoolApiConfigTest {

    @AfterTest
    fun reset() {
        SchoolApiConfig.configure("https://empuci.duckdns.org")
    }

    @Test
    fun buildsTenantApiUrl() {
        assertEquals(
            "https://empuci.duckdns.org/greenfield-academy/api/v1/students",
            SchoolApiConfig.schoolApiUrl("greenfield-academy", "/students")
        )
    }

    @Test
    fun usesConfiguredHttpsOrigin() {
        SchoolApiConfig.configure("https://api.school.example.test/")
        assertEquals(
            "https://api.school.example.test/greenfield-academy/api/v1/subscription/current",
            SchoolApiConfig.schoolApiUrl("greenfield-academy", "/subscription/current")
        )
    }

    @Test
    fun rejectsInsecureOrPathOrigins() {
        assertFailsWith<IllegalArgumentException> { SchoolApiConfig.configure("http://api.example.test") }
        assertFailsWith<IllegalArgumentException> { SchoolApiConfig.configure("https://api.example.test/base") }
    }

    @Test
    fun rejectsUnsafeEndpointPaths() {
        assertFailsWith<IllegalArgumentException> { SchoolApiConfig.schoolApiUrl("greenfield-academy", "students") }
        assertFailsWith<IllegalArgumentException> { SchoolApiConfig.schoolApiUrl("greenfield-academy", "/../users") }
        assertFailsWith<IllegalArgumentException> { SchoolApiConfig.schoolApiUrl("Bad Slug", "/students") }
    }
}
