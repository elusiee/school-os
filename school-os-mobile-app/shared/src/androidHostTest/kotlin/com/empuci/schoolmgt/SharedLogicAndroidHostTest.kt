package com.empuci.schoolmgt

import com.empuci.schoolmgt.core.navigation.AppRoute
import com.empuci.schoolmgt.core.security.ENDPOINT_RULES
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SharedLogicAndroidHostTest {

    @Test
    fun navigationRoutesAreStable() {
        assertEquals(AppRoute.Students, AppRoute.fromModuleId("STUDENT_VIEW"))
        assertEquals(AppRoute.Finance, AppRoute.fromKey("FINANCE"))
    }

    @Test
    fun endpointCatalogIsPopulated() {
        assertTrue(ENDPOINT_RULES.size > 100)
        assertTrue(ENDPOINT_RULES.any { it.method == "GET" && it.path == "/students" })
    }
}
