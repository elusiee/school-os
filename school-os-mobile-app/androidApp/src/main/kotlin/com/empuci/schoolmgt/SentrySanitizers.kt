package com.empuci.schoolmgt

object SentrySanitizers {
    private val bearerRegex = Regex("(?i)bearer\\s+[A-Za-z0-9._\\-]+")

    fun redactBearerMessage(message: String?): String? {
        if (message == null) return null
        return bearerRegex.replace(message, "Bearer [REDACTED]")
    }

    fun scrubHeaders(headers: MutableMap<String, String>?) {
        if (headers == null) return
        val keysToRedact = headers.keys.filter { k ->
            val lower = k.lowercase()
            lower == "authorization" || lower == "cookie" || lower == "set-cookie"
        }
        keysToRedact.forEach { headers[it] = "[REDACTED]" }
    }
}
