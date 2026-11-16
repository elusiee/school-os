package com.empuci.schoolmgt.feature.auth.data

import com.empuci.schoolmgt.feature.auth.domain.recaptchaSiteKeyForRequest
import com.empuci.schoolmgt.core.network.SchoolApiConfig
import com.empuci.schoolmgt.core.network.SchoolApiHttpException
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

@Serializable data class PublicAuthConfig(val recaptchaEnabled: Boolean, val recaptchaSiteKey: String? = null)
@Serializable data class ForgotPasswordRequest(val email: String, val recaptchaToken: String?)
@Serializable data class ResetPasswordRequest(val token: String, val newPassword: String)
@Serializable data class OrganizationRegistrationRequest(
 val schoolSlug: String, val organizationName: String, val email: String,
 val ownerEmail: String, val ownerPassword: String, val ownerFirstName: String,
 val ownerLastName: String, val recaptchaToken: String?,
 val address: String? = null, val phone: String? = null,
 val ownerOtherNames: String? = null, val ownerPhone: String? = null
)

/** Public calls deliberately never attach the school session's bearer token. */
class PublicAuthApi(private val client: HttpClient) {
 suspend fun config(): PublicAuthConfig {
  val response = client.get("${SchoolApiConfig.BASE_URL}/api/v1/public/config") { expectSuccess = false }
  check(response.status.value, response.bodyAsText())
  return response.body()
 }
 suspend fun forgot(slug: String, request: ForgotPasswordRequest) = post(SchoolApiConfig.schoolApiUrl(slug, "/auth/forgot-password"), request)
 suspend fun reset(slug: String, request: ResetPasswordRequest) = post(SchoolApiConfig.schoolApiUrl(slug, "/auth/reset-password"), request)
 suspend fun register(request: OrganizationRegistrationRequest) = post("${SchoolApiConfig.BASE_URL}/api/v1/auth/register", request)
 private suspend inline fun <reified T> post(url: String, body: T) {
  val response = client.post(url) { expectSuccess = false; contentType(ContentType.Application.Json); setBody(body) }
  check(response.status.value, response.bodyAsText())
 }
 private fun check(status: Int, body: String) {
  if (status !in 200..299) {
   val message = runCatching { (Json.parseToJsonElement(body) as? JsonObject)?.get("message")?.jsonPrimitive?.contentOrNull }.getOrNull()
   throw SchoolApiHttpException(status, message)
  }
 }
}
class PublicAuthRepository(private val api: PublicAuthApi) {
 suspend fun config() = api.config().let { config ->
  config.copy(recaptchaSiteKey = recaptchaSiteKeyForRequest(config.recaptchaEnabled, config.recaptchaSiteKey))
 }
 suspend fun forgot(slug: String, email: String, token: String?) = api.forgot(slug, ForgotPasswordRequest(email, token))
 suspend fun reset(slug: String, token: String, password: String) = api.reset(slug, ResetPasswordRequest(token, password))
 suspend fun register(request: OrganizationRegistrationRequest) = api.register(request)
}
