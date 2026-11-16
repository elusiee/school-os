package com.empuci.schoolmgt.core.network

/** Local development only; move to build configuration and HTTPS for production. */
object SchoolApiConfig {
    const val BASE_URL = "https://empuci-staging.duckdns.org"

    fun schoolApiUrl(schoolSlug: String, endpoint: String): String {
        require(Regex("[a-z0-9]+(?:-[a-z0-9]+)*").matches(schoolSlug)) {
            "Invalid school slug"
        }
        require(
            endpoint.startsWith("/") &&
                !endpoint.startsWith("//") &&
                ".." !in endpoint &&
                "?" !in endpoint &&
                "#" !in endpoint
        ) { "Use an absolute API endpoint path without query parameters" }

        return "$BASE_URL/$schoolSlug/api/v1$endpoint"
    }
}
