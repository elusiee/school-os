package com.empuci.schoolmgt.feature.auth.domain

/** The server decides whether verification is required in this environment.
 * Disabled mode needs no Google key; configuration failures never imply disabled mode.
 */
fun recaptchaSiteKeyForRequest(enabled: Boolean, siteKey: String?): String? {
    if (!enabled) return null
    val key = siteKey?.trim()
    require(key != null && Regex("[A-Za-z0-9_-]+").matches(key)) {
        "Security verification is enabled but its site key is missing or invalid. Contact your school."
    }
    return key
}
