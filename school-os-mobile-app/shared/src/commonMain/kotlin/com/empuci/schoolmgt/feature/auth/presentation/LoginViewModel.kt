package com.empuci.schoolmgt.feature.auth.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.feature.auth.domain.AuthRepository
import com.empuci.schoolmgt.feature.auth.data.*
import com.empuci.schoolmgt.feature.auth.data.model.LoginOutcome
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.random.Random

enum class AuthForm { LOGIN, REGISTER, FORGOT, RESET }
data class AuthFormState(
 val form: AuthForm = AuthForm.LOGIN, val schoolSlug: String = "", val email: String = "", val password: String = "",
 val organizationName: String = "", val organizationEmail: String = "", val firstName: String = "", val lastName: String = "",
 val resetToken: String = "", val isLoading: Boolean = false, val errorMessage: String? = null,
 val notice: String? = null, val challenge: CaptchaChallenge? = null,
 val twoFactorChallengeToken: String? = null, val twoFactorCode: String = "", val twoFactorExpiresIn: Long = 0
)
class LoginViewModel(private val authRepository: AuthRepository, private val publicAuth: PublicAuthRepository): ViewModel() {
 private val mutable = MutableStateFlow(AuthFormState())
 val state: StateFlow<AuthFormState> = mutable
 private var verification: CompletableDeferred<String>? = null
 fun edit(change: (AuthFormState) -> AuthFormState) { if (!mutable.value.isLoading) mutable.value = change(mutable.value).copy(errorMessage = null, notice = null) }
 fun form(value: AuthForm) = edit { it.copy(form = value, password = "", resetToken = "", twoFactorChallengeToken = null, twoFactorCode = "") }
 fun captcha(id: String, result: Result<String>) {
  if (mutable.value.challenge?.id != id) return
  result.fold({ verification?.complete(it) }, { verification?.completeExceptionally(it) })
 }
 fun submit() {
  val s = mutable.value
  if (s.isLoading) return
  if (s.form == AuthForm.LOGIN && s.twoFactorChallengeToken != null) { submitTwoFactor(); return }
  val error = when {
   !Regex("[a-z0-9]+(?:-[a-z0-9]+)*").matches(s.schoolSlug.trim().lowercase()) -> "Enter your school identifier."
   s.form != AuthForm.RESET && (!s.email.contains('@') || s.email.isBlank()) -> "Enter a valid email address."
   s.form in listOf(AuthForm.LOGIN, AuthForm.REGISTER, AuthForm.RESET) && s.password.isBlank() -> "Enter a password."
   s.form in listOf(AuthForm.REGISTER, AuthForm.RESET) && s.password.length < 8 -> "Use at least 8 characters for the new password."
   s.form == AuthForm.RESET && s.resetToken.isBlank() -> "Enter the reset token from your email."
   s.form == AuthForm.REGISTER && (s.organizationName.isBlank() || !s.organizationEmail.contains('@') || s.firstName.isBlank() || s.lastName.isBlank()) -> "Complete the school and owner details."
   else -> null
  }
  if (error != null) { mutable.value = s.copy(errorMessage = error); return }
  mutable.value = s.copy(isLoading = true, errorMessage = null, notice = null)
  viewModelScope.launch {
   try {
    val token = if (s.form == AuthForm.RESET) null else {
     val config = publicAuth.config()
     if (!config.recaptchaEnabled) null else {
      val pending = CompletableDeferred<String>(); verification = pending
      val action = when(s.form) { AuthForm.LOGIN -> "login"; AuthForm.REGISTER -> "register"; else -> "forgot_password" }
      mutable.value = mutable.value.copy(challenge = CaptchaChallenge(Random.nextBytes(24).joinToString("") { (it.toInt() and 255).toString(16).padStart(2,'0') }, config.recaptchaSiteKey!!, action))
      withTimeout(45000) { pending.await() }
     }
    }
    mutable.value = mutable.value.copy(challenge = null)
    val slug = s.schoolSlug.trim().lowercase()
    when(s.form) {
     AuthForm.LOGIN -> {
      val outcome = authRepository.login(slug, s.email.trim(), s.password, token).getOrThrow()
      if (outcome is LoginOutcome.TwoFactorRequired) {
       mutable.value = mutable.value.copy(password = "", twoFactorChallengeToken = outcome.challengeToken, twoFactorExpiresIn = outcome.expiresIn, notice = "Enter the 6-digit code from your authenticator app (or a recovery code).")
       return@launch
      }
     }
     AuthForm.FORGOT -> publicAuth.forgot(slug, s.email.trim(), token)
     AuthForm.RESET -> publicAuth.reset(slug, s.resetToken.trim(), s.password)
     AuthForm.REGISTER -> publicAuth.register(OrganizationRegistrationRequest(slug, s.organizationName.trim(), s.organizationEmail.trim(), s.email.trim(), s.password, s.firstName.trim(), s.lastName.trim(), token))
    }
    mutable.value = mutable.value.copy(password = "", resetToken = "", twoFactorChallengeToken = null, twoFactorCode = "", notice = when(s.form) {
     AuthForm.FORGOT -> "If an account exists, password reset instructions will be sent to your email."
     AuthForm.RESET -> "Password updated. You can sign in now."
     AuthForm.REGISTER -> "School registered. You can sign in now."
     else -> null
    })
   } catch (e: TimeoutCancellationException) {
    mutable.value = mutable.value.copy(errorMessage = "Security verification timed out. Please try again.")
   } catch (e: CancellationException) { throw e
   } catch (e: Exception) { mutable.value = mutable.value.copy(errorMessage = e.message ?: "Unable to complete this request.")
   } finally { verification?.cancel(); verification = null; mutable.value = mutable.value.copy(isLoading = false, challenge = null) }
  }
 }

 private fun submitTwoFactor() {
  val s = mutable.value
  val token = s.twoFactorChallengeToken ?: return
  val code = s.twoFactorCode.trim()
  if (code.isBlank()) { mutable.value = s.copy(errorMessage = "Enter your verification code."); return }
  mutable.value = s.copy(isLoading = true, errorMessage = null, notice = null)
  viewModelScope.launch {
   try {
    authRepository.completeTwoFactorLogin(s.schoolSlug.trim().lowercase(), token, code).getOrThrow()
    mutable.value = mutable.value.copy(twoFactorChallengeToken = null, twoFactorCode = "", password = "")
   } catch (e: CancellationException) { throw e
   } catch (e: Exception) { mutable.value = mutable.value.copy(errorMessage = e.message ?: "Unable to verify code.") }
   finally { mutable.value = mutable.value.copy(isLoading = false) }
  }
 }

 fun cancelTwoFactor() { mutable.value = mutable.value.copy(twoFactorChallengeToken = null, twoFactorCode = "", errorMessage = null, notice = null) }
}
