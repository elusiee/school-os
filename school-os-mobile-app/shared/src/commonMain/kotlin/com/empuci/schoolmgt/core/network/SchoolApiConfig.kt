package com.empuci.schoolmgt.core.network

/**
 * API origin for the school app. Hosts configure it at startup from build configuration
 * (Android BuildConfig / iOS Info.plist). HTTPS is required except for explicit local
 * development addresses, so credentials are never sent in clear text over the internet.
 */
object SchoolApiConfig {

    private const val DEFAULT_BASE_URL = "https://school-os-api.duckdns.org"

    /** Sent on every request because the API rejects requests with a missing Origin header. */
    const val MOBILE_ORIGIN = "http://localhost:5173"

    private val HTTPS_ORIGIN = Regex("^https://[A-Za-z0-9.-]+(?::[0-9]{1,5})?$")
    private val LOCAL_HTTP_ORIGIN = Regex("^http://(?:localhost|127\\.0\\.0\\.1|192\\.168\\.\\d{1,3}\\.\\d{1,3})(?::[0-9]{1,5})?$")

    private var configuredBaseUrl: String = DEFAULT_BASE_URL

    val baseUrl: String
        get() = configuredBaseUrl.trimEnd('/')

    /** Called once from each platform host before any API request. */
    fun configure(baseUrl: String) {
        val trimmed = baseUrl.trim().trimEnd('/')
        require(HTTPS_ORIGIN.matches(trimmed) || LOCAL_HTTP_ORIGIN.matches(trimmed)) {
            "API base URL must be an HTTPS origin, or an explicit local development address"
        }
        configuredBaseUrl = trimmed
    }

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

        return "$baseUrl/$schoolSlug/api/v1$endpoint"
    }
}
