package com.empuci.schoolmgt.feature.auth.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.feature.auth.data.DiscoveredSchoolDto
import com.empuci.schoolmgt.feature.auth.data.SchoolDiscoveryApi
import com.empuci.schoolmgt.feature.auth.data.OrganizationRegistrationRequest
import com.empuci.schoolmgt.feature.auth.data.PublicAuthRepository
import com.empuci.schoolmgt.feature.auth.data.model.LoginOutcome
import com.empuci.schoolmgt.feature.auth.domain.AuthRepository
import com.empuci.schoolmgt.core.network.SchoolApiHttpException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlin.random.Random

enum class AuthForm { LOGIN, REGISTER, FORGOT, RESET }
enum class DiscoveryStage { EMAIL, CODE, SCHOOL_SELECT, PASSWORD, SCHOOL_FINDER, DIRECT_LOGIN }

data class AuthFormState(
    val form: AuthForm = AuthForm.LOGIN,
    val discoveryStage: DiscoveryStage = DiscoveryStage.EMAIL,
    val schoolSlug: String = "",
    val email: String = "",
    val password: String = "",
    val discoveryCode: String = "",
    val discoveryToken: String? = null, // memory only
    val discoveredSchools: List<DiscoveredSchoolDto> = emptyList(),
    val selectedSchoolId: String? = null,
    val selectedSchoolName: String? = null,
    val selectedSchoolLogoUrl: String? = null,
    val finderSchoolName: String = "",
    val organizationName: String = "",
    val organizationEmail: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val resetToken: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val notice: String? = null,
    val challenge: CaptchaChallenge? = null,
    val twoFactorChallengeToken: String? = null,
    val twoFactorCode: String = "",
    val twoFactorExpiresIn: Long = 0,
    val needsEmailVerification: Boolean = false,
    val resendNotice: String? = null,
)

class LoginViewModel(
    private val authRepository: AuthRepository,
    private val publicAuth: PublicAuthRepository,
    private val discoveryApi: SchoolDiscoveryApi,
) : ViewModel() {
    private val mutable = MutableStateFlow(AuthFormState())
    val state: StateFlow<AuthFormState> = mutable
    private var verification: CompletableDeferred<String>? = null

    fun edit(change: (AuthFormState) -> AuthFormState) {
        if (!mutable.value.isLoading) mutable.value = change(mutable.value).copy(errorMessage = null, notice = null, resendNotice = null)
    }

    fun form(value: AuthForm) = edit {
        it.copy(
            form = value,
            discoveryStage = DiscoveryStage.EMAIL,
            password = "",
            resetToken = "",
            discoveryCode = "",
            discoveryToken = null,
            discoveredSchools = emptyList(),
            selectedSchoolId = null,
            selectedSchoolName = null,
            selectedSchoolLogoUrl = null,
            finderSchoolName = "",
            schoolSlug = "",
            twoFactorChallengeToken = null,
            twoFactorCode = "",
            needsEmailVerification = false,
            resendNotice = null,
        )
    }

    fun captcha(id: String, result: Result<String>) {
        if (mutable.value.challenge?.id != id) return
        result.fold({ verification?.complete(it) }, { verification?.completeExceptionally(it) })
    }

    fun restartDiscovery(message: String? = null) {
        mutable.value = mutable.value.copy(
            discoveryStage = DiscoveryStage.EMAIL,
            discoveryCode = "",
            discoveryToken = null,
            discoveredSchools = emptyList(),
            selectedSchoolId = null,
            selectedSchoolName = null,
            selectedSchoolLogoUrl = null,
            finderSchoolName = "",
            schoolSlug = "",
            password = "",
            twoFactorChallengeToken = null,
            twoFactorCode = "",
            needsEmailVerification = false,
            resendNotice = null,
            errorMessage = message,
            notice = null,
            isLoading = false,
        )
    }

    fun selectDiscoveredSchool(school: DiscoveredSchoolDto) {
        val s = mutable.value
        if (s.isLoading || s.discoveryToken == null) return
        mutable.value = s.copy(isLoading = true, errorMessage = null, notice = null)
        viewModelScope.launch {
            try {
                val token = s.discoveryToken
                if (token == null) { restartDiscovery("Your sign-in verification expired. Start again."); return@launch }
                val selected = discoveryApi.select(s.email, school.schoolId, school.selectionToken)
                mutable.value = mutable.value.copy(
                    discoveryToken = null, // consumed/ no longer needed
                    discoveredSchools = emptyList(),
                    selectedSchoolId = school.schoolId,
                    selectedSchoolName = selected.schoolName.ifBlank { school.schoolName },
                    selectedSchoolLogoUrl = school.logoUrl,
                    schoolSlug = selected.schoolSlug,
                    discoveryStage = DiscoveryStage.PASSWORD,
                    password = "",
                    needsEmailVerification = false,
                    resendNotice = null,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: SchoolApiHttpException) {
                if (e.statusCode == 401 || e.statusCode == 403) restartDiscovery("Your sign-in verification expired. Start again.")
                else mutable.value = mutable.value.copy(errorMessage = e.message ?: "Unable to select school.")
            } catch (e: Exception) {
                mutable.value = mutable.value.copy(errorMessage = e.message ?: "Unable to select school.")
            } finally {
                mutable.value = mutable.value.copy(isLoading = false)
            }
        }
    }

    fun submit() {
        val s = mutable.value
        if (s.isLoading) return
        if (s.form == AuthForm.LOGIN && s.twoFactorChallengeToken != null) { submitTwoFactor(); return }
        when (s.form) {
            AuthForm.LOGIN -> submitDiscoveryLogin()
            AuthForm.FORGOT, AuthForm.RESET, AuthForm.REGISTER -> submitLegacyForm()
        }
    }

    private fun submitDiscoveryLogin() {
        val s = mutable.value
        when (s.discoveryStage) {
            DiscoveryStage.EMAIL -> startDiscovery()
            DiscoveryStage.CODE -> verifyCode()
            DiscoveryStage.SCHOOL_SELECT -> mutable.value = s.copy(errorMessage = "Select your school to continue.")
            DiscoveryStage.PASSWORD -> submitPassword()
            DiscoveryStage.SCHOOL_FINDER -> submitSchoolFinder()
            DiscoveryStage.DIRECT_LOGIN -> submitPassword()
        }
    }

    fun openSchoolFinder() {
        val s = mutable.value
        if (s.isLoading) return
        mutable.value = s.copy(
            discoveryStage = DiscoveryStage.SCHOOL_FINDER,
            finderSchoolName = "",
            schoolSlug = "",
            selectedSchoolName = null,
            selectedSchoolLogoUrl = null,
            selectedSchoolId = null,
            errorMessage = null,
            notice = null,
            password = "",
            needsEmailVerification = false,
            resendNotice = null,
        )
    }

    fun onFinderSchoolNameChanged(name: String) {
        edit { it.copy(finderSchoolName = name, schoolSlug = slugifySchoolName(name)) }
    }

    private fun submitSchoolFinder() {
        val s = mutable.value
        val slug = slugifySchoolName(s.finderSchoolName)
        if (slug.isBlank() || !Regex("[a-z0-9]+(?:-[a-z0-9]+)*").matches(slug)) {
            mutable.value = s.copy(errorMessage = "Enter your school name so we can find its address.")
            return
        }
        mutable.value = s.copy(
            schoolSlug = slug,
            selectedSchoolName = s.finderSchoolName.trim().ifBlank { slug },
            selectedSchoolLogoUrl = null,
            selectedSchoolId = null,
            discoveryStage = DiscoveryStage.DIRECT_LOGIN,
            errorMessage = null,
            notice = null,
            password = "",
        )
    }

    private fun startDiscovery() {
        val s = mutable.value
        if (!s.email.contains('@') || s.email.isBlank()) { mutable.value = s.copy(errorMessage = "Enter a valid email address."); return }
        mutable.value = s.copy(isLoading = true, errorMessage = null, notice = null)
        viewModelScope.launch {
            try {
                val captcha = obtainCaptchaToken("school-discovery")
                val res = discoveryApi.start(s.email, captcha)
                mutable.value = mutable.value.copy(
                    discoveryStage = DiscoveryStage.CODE,
                    notice = res.message.ifBlank { "If this email has a School OS account, a verification code was sent." },
                    discoveryCode = "",
                )
            } catch (e: TimeoutCancellationException) {
                mutable.value = mutable.value.copy(errorMessage = "Security verification timed out. Please try again.")
            } catch (e: CancellationException) { throw e
            } catch (e: SchoolApiHttpException) {
                mutable.value = mutable.value.copy(errorMessage = e.message ?: "Unable to send verification code.")
            } catch (e: Exception) {
                mutable.value = mutable.value.copy(errorMessage = e.message ?: "Unable to send verification code.")
            } finally { verification?.cancel(); verification = null; mutable.value = mutable.value.copy(isLoading = false, challenge = null) }
        }
    }

    private fun verifyCode() {
        val s = mutable.value
        val code = s.discoveryCode.trim()
        if (!Regex("\\d{6}").matches(code)) { mutable.value = s.copy(errorMessage = "Enter the 6-digit code."); return }
        mutable.value = s.copy(isLoading = true, errorMessage = null, notice = null)
        viewModelScope.launch {
            var verifiedToken: String? = null
            try {
                verifiedToken = discoveryApi.verify(s.email, code).discoveryToken
                mutable.value = mutable.value.copy(discoveryToken = verifiedToken)
            } catch (e: CancellationException) { throw e
            } catch (e: SchoolApiHttpException) {
                mutable.value = mutable.value.copy(
                    errorMessage = if (e.statusCode == 401 || e.statusCode == 403) "That code did not work, or it has expired. Try again." else (e.message ?: "Unable to verify code."),
                    isLoading = false,
                )
                return@launch
            } catch (e: Exception) {
                mutable.value = mutable.value.copy(errorMessage = e.message ?: "Unable to verify code.", isLoading = false)
                return@launch
            }

            try {
                val schools = discoveryApi.schools(s.email, verifiedToken).schools
                if (schools.isEmpty()) {
                    mutable.value = mutable.value.copy(
                        discoveryToken = null,
                        discoveredSchools = emptyList(),
                        discoveryStage = DiscoveryStage.SCHOOL_SELECT,
                        notice = "No active school accounts were found for this email address.",
                    )
                } else if (schools.size == 1) {
                    val school = schools.first()
                    val selected = discoveryApi.select(s.email, school.schoolId, school.selectionToken)
                    mutable.value = mutable.value.copy(
                        discoveryToken = null,
                        discoveredSchools = emptyList(),
                        selectedSchoolId = school.schoolId,
                        selectedSchoolName = selected.schoolName.ifBlank { school.schoolName },
                        selectedSchoolLogoUrl = school.logoUrl,
                        schoolSlug = selected.schoolSlug,
                        discoveryStage = DiscoveryStage.PASSWORD,
                        password = "",
                        needsEmailVerification = false,
                        resendNotice = null,
                    )
                } else {
                    mutable.value = mutable.value.copy(
                        discoveryToken = null,
                        discoveredSchools = schools,
                        discoveryStage = DiscoveryStage.SCHOOL_SELECT,
                        notice = "Choose the school you want to sign in to.",
                    )
                }
            } catch (e: CancellationException) { throw e
            } catch (e: SchoolApiHttpException) {
                if (e.statusCode == 401 || e.statusCode == 403) restartDiscovery("Your sign-in verification expired. Start again.")
                else restartDiscovery("We couldn't load your schools. Please start again.")
            } catch (e: Exception) {
                restartDiscovery("We couldn't load your schools. Please start again.")
            } finally {
                mutable.value = mutable.value.copy(isLoading = false)
            }
        }
    }

    private fun submitPassword() {
        val s = mutable.value
        val slug = s.schoolSlug.trim().lowercase()
        if (!Regex("[a-z0-9]+(?:-[a-z0-9]+)*").matches(slug)) {
            if (s.discoveryStage == DiscoveryStage.DIRECT_LOGIN) { mutable.value = s.copy(errorMessage = "Enter your school name to continue."); return }
            restartDiscovery("Select your school to continue."); return
        }
        if (!s.email.contains('@') || s.email.isBlank()) { mutable.value = s.copy(errorMessage = "Enter a valid email address."); return }
        if (s.password.isBlank()) { mutable.value = s.copy(errorMessage = "Enter your password."); return }
        mutable.value = s.copy(isLoading = true, errorMessage = null, notice = null, needsEmailVerification = false, resendNotice = null)
        viewModelScope.launch {
            try {
                val token = obtainCaptchaToken("login")
                val outcome = authRepository.login(slug, s.email.trim(), s.password, token).getOrThrow()
                if (outcome is LoginOutcome.TwoFactorRequired) {
                    mutable.value = mutable.value.copy(
                        password = "",
                        twoFactorChallengeToken = outcome.challengeToken,
                        twoFactorExpiresIn = outcome.expiresIn,
                        notice = "Enter the 6-digit code from your authenticator app (or a recovery code).",
                    )
                }
            } catch (e: TimeoutCancellationException) {
                mutable.value = mutable.value.copy(errorMessage = "Security verification timed out. Please try again.")
            } catch (e: CancellationException) { throw e
            } catch (e: SchoolApiHttpException) {
                val code = e.code
                if (code == "EMAIL_NOT_VERIFIED") {
                    mutable.value = mutable.value.copy(needsEmailVerification = true, errorMessage = "Please confirm your school email before signing in.")
                } else {
                    mutable.value = mutable.value.copy(errorMessage = e.message ?: "Unable to sign in.")
                }
            } catch (e: Exception) {
                mutable.value = mutable.value.copy(errorMessage = e.message ?: "Unable to sign in.")
            } finally { verification?.cancel(); verification = null; mutable.value = mutable.value.copy(isLoading = false, challenge = null) }
        }
    }

    fun resendVerification() {
        val s = mutable.value
        if (s.isLoading) return
        val slug = s.schoolSlug.trim().lowercase()
        if (s.email.isBlank() || s.password.isBlank() || slug.isBlank()) {
            mutable.value = s.copy(errorMessage = "Enter your password, then resend the verification email.")
            return
        }
        mutable.value = s.copy(isLoading = true, errorMessage = null, resendNotice = null)
        viewModelScope.launch {
            try {
                authRepository.resendVerification(slug, s.email.trim(), s.password).getOrThrow()
                mutable.value = mutable.value.copy(resendNotice = "A new verification link is on its way. Check your inbox.")
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) {
                mutable.value = mutable.value.copy(errorMessage = e.message ?: "Could not resend verification email.")
            } finally {
                mutable.value = mutable.value.copy(isLoading = false)
            }
        }
    }

    private fun submitLegacyForm() {
        val s = mutable.value
        val error = when {
            !Regex("[a-z0-9]+(?:-[a-z0-9]+)*").matches(s.schoolSlug.trim().lowercase()) && s.form != AuthForm.REGISTER -> "Enter your school identifier."
            s.form == AuthForm.REGISTER && !Regex("[a-z0-9]+(?:-[a-z0-9]+)*").matches(s.schoolSlug.trim().lowercase()) -> "Enter your school identifier."
            s.form != AuthForm.RESET && (!s.email.contains('@') || s.email.isBlank()) -> "Enter a valid email address."
            s.form in listOf(AuthForm.REGISTER, AuthForm.RESET) && s.password.isBlank() -> "Enter a password."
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
                    val action = when (s.form) { AuthForm.REGISTER -> "register"; AuthForm.FORGOT -> "forgot_password"; else -> "login" }
                    obtainCaptchaToken(action)
                }
                mutable.value = mutable.value.copy(challenge = null)
                val slug = s.schoolSlug.trim().lowercase()
                when (s.form) {
                    AuthForm.FORGOT -> publicAuth.forgot(slug, s.email.trim(), token)
                    AuthForm.RESET -> publicAuth.reset(slug, s.resetToken.trim(), s.password)
                    AuthForm.REGISTER -> publicAuth.register(OrganizationRegistrationRequest(slug, s.organizationName.trim(), s.organizationEmail.trim(), s.email.trim(), s.password, s.firstName.trim(), s.lastName.trim(), token))
                    AuthForm.LOGIN -> Unit
                }
                mutable.value = mutable.value.copy(password = "", resetToken = "", notice = when (s.form) {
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

    private suspend fun obtainCaptchaToken(action: String): String? {
        val config = publicAuth.config()
        if (!config.recaptchaEnabled) return null
        val pending = CompletableDeferred<String>(); verification = pending
        mutable.value = mutable.value.copy(challenge = CaptchaChallenge(Random.nextBytes(24).joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }, config.recaptchaSiteKey!!, action))
        return withTimeout(45000) { pending.await() }
    }

    private fun submitTwoFactor() {
        val s = mutable.value
        val token = s.twoFactorChallengeToken ?: return
        val code = s.twoFactorCode.trim()
        if (code.isBlank()) { mutable.value = s.copy(errorMessage = "Enter your verification code."); return }
        val slug = s.schoolSlug.trim().lowercase() // bound at school selection time
        mutable.value = s.copy(isLoading = true, errorMessage = null, notice = null)
        viewModelScope.launch {
            try {
                authRepository.completeTwoFactorLogin(slug, token, code).getOrThrow()
                mutable.value = mutable.value.copy(twoFactorChallengeToken = null, twoFactorCode = "", password = "")
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) { mutable.value = mutable.value.copy(errorMessage = e.message ?: "Unable to verify code.") }
            finally { mutable.value = mutable.value.copy(isLoading = false) }
        }
    }

    fun cancelTwoFactor() { mutable.value = mutable.value.copy(twoFactorChallengeToken = null, twoFactorCode = "", errorMessage = null, notice = null) }
}

private fun slugifySchoolName(name: String): String {
    return name.trim()
        .lowercase()
        .replace(Regex("['’`]"), "")
        .replace(Regex("[^a-z0-9]+"), "-")
        .replace(Regex("^-+|-+$"), "")
}
