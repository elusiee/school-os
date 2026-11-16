package com.empuci.schoolmgt.core.network

import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.compression.ContentEncoding

/** Negotiate and decode HTTP responses. Request bodies remain ordinary compact JSON. */
internal fun HttpClientConfig<*>.installSchoolResponseCompression() {
 install(ContentEncoding) { gzip() }
}
