package com.empuci.schoolmgt.feature.auth.presentation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.empuci.schoolmgt.feature.assets.PublicBrandingApi
import com.empuci.schoolmgt.feature.assets.decodeImageOrNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.koin.compose.koinInject
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*

/** SchoolOS "Aurora" authentication shell: brand header card with the existing auth forms below it. */
@Composable
fun LoginScreen(viewModel: LoginViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var legalOpen by remember { mutableStateOf(false) }
    if (legalOpen) {
        com.empuci.schoolmgt.feature.legal.LegalRoute(onBack = { legalOpen = false })
        return
    }
    var passwordVisible by remember(state.form) { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    val twoFactorPending = state.form == AuthForm.LOGIN && state.twoFactorChallengeToken != null
    val title = when {
        twoFactorPending -> "Two-factor verification"
        state.form == AuthForm.LOGIN -> "Welcome back"
        state.form == AuthForm.REGISTER -> "Register your school"
        state.form == AuthForm.FORGOT -> "Forgot password"
        else -> "Reset password"
    }
    val subtitle = when {
        twoFactorPending -> "Enter the code from your authenticator app, or a recovery code"
        state.form == AuthForm.LOGIN -> "Sign in to your school workspace"
        state.form == AuthForm.REGISTER -> "Create your school workspace in minutes"
        state.form == AuthForm.FORGOT -> "We will email you reset instructions"
        else -> "Enter your token and choose a new password"
    }
    val action = when {
        twoFactorPending -> "VERIFY CODE"
        state.form == AuthForm.LOGIN -> "SIGN IN"
        state.form == AuthForm.REGISTER -> "REGISTER SCHOOL"
        state.form == AuthForm.FORGOT -> "SEND RESET INSTRUCTIONS"
        else -> "RESET PASSWORD"
    }
    val scheme = MaterialTheme.colorScheme
    val (heroBrush, heroInk) = schoolOSHeroPalette()
    // Show the school's own logo (public endpoint) once a plausible school identifier has been typed.
    val publicBranding: PublicBrandingApi = koinInject()
    var schoolLogo by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(state.schoolSlug) {
        val slug = state.schoolSlug.trim().lowercase()
        if (!Regex("[a-z0-9-]{3,63}").matches(slug)) { schoolLogo = null; return@LaunchedEffect }
        delay(800)
        schoolLogo = try { publicBranding.logo(slug)?.let { decodeImageOrNull(it) } } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
    }

    Box(
        Modifier.fillMaxSize().background(scheme.background)
            .drawBehind {
                drawCircle(scheme.primary.copy(alpha = 0.10f), radius = 190.dp.toPx(), center = Offset(size.width, 0f))
                drawCircle(scheme.tertiary.copy(alpha = 0.08f), radius = 210.dp.toPx(), center = Offset(0f, size.height))
            }.imePadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.widthIn(max = SchoolOSSize.formMax).fillMaxWidth()
                .verticalScroll(rememberScrollState()).padding(SchoolOSSpace.screen),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(), shape = SchoolOSShape.hero, color = scheme.surface,
                shadowElevation = 10.dp, border = BorderStroke(SchoolOSSize.hairline, scheme.outlineVariant)
            ) {
                Column(Modifier.fillMaxWidth()) {
                    // Brand header
                    Column(
                        Modifier.fillMaxWidth().background(heroBrush).schoolOSGlow(heroInk)
                            .padding(horizontal = SchoolOSSpace.xl, vertical = SchoolOSSpace.xl + SchoolOSSpace.sm),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            Modifier.size(64.dp).clip(SchoolOSShape.card).background(heroInk.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            val logoImage = schoolLogo
                            if (logoImage != null) Image(logoImage, "School logo", Modifier.size(52.dp), contentScale = ContentScale.Fit)
                            else Icon(Icons.Default.School, contentDescription = null, modifier = Modifier.size(34.dp), tint = heroInk)
                        }
                        Spacer(Modifier.height(SchoolOSSpace.md))
                        Text("SchoolOS", color = heroInk, style = MaterialTheme.typography.headlineLarge)
                        Text("Manage your school smarter", color = heroInk.copy(alpha = 0.85f), textAlign = TextAlign.Center)
                    }

                    Column(Modifier.fillMaxWidth().padding(SchoolOSSpace.xl)) {
                        Text(title, style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(SchoolOSSpace.xs))
                        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                        Spacer(Modifier.height(SchoolOSSpace.xl))
                        Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
                            SchoolOSTextField(state.schoolSlug,
                                { value -> viewModel.edit { it.copy(schoolSlug = value) } },
                                "School Identifier", modifier = Modifier.fillMaxWidth(),
                                enabled = !state.isLoading && !twoFactorPending, singleLine = true)
                            if (twoFactorPending) {
                                SchoolOSTextField(state.twoFactorCode,
                                    { value -> viewModel.edit { it.copy(twoFactorCode = value) } },
                                    "Verification code", modifier = Modifier.fillMaxWidth(), enabled = !state.isLoading,
                                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                            } else {
                                if (state.form == AuthForm.REGISTER) {
                                    SchoolOSTextField(state.organizationName,
                                        { value -> viewModel.edit { it.copy(organizationName = value) } },
                                        "School name", enabled = !state.isLoading, singleLine = true)
                                    SchoolOSTextField(state.organizationEmail,
                                        { value -> viewModel.edit { it.copy(organizationEmail = value) } },
                                        "School email", enabled = !state.isLoading, singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
                                    SchoolOSTextField(state.firstName,
                                        { value -> viewModel.edit { it.copy(firstName = value) } },
                                        "Owner first name", enabled = !state.isLoading, singleLine = true)
                                    SchoolOSTextField(state.lastName,
                                        { value -> viewModel.edit { it.copy(lastName = value) } },
                                        "Owner last name", enabled = !state.isLoading, singleLine = true)
                                }
                                if (state.form != AuthForm.RESET) {
                                    SchoolOSTextField(state.email,
                                        { value -> viewModel.edit { it.copy(email = value) } },
                                        if (state.form == AuthForm.REGISTER) "Owner email" else "Email",
                                        modifier = Modifier.fillMaxWidth(), enabled = !state.isLoading,
                                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
                                }
                                if (state.form == AuthForm.RESET) {
                                    SchoolOSTextField(state.resetToken,
                                        { value -> viewModel.edit { it.copy(resetToken = value) } },
                                        "Reset token from email", enabled = !state.isLoading)
                                }
                                if (state.form != AuthForm.FORGOT) {
                                    SchoolOSTextField(state.password,
                                        { value -> viewModel.edit { it.copy(password = value) } },
                                        if (state.form == AuthForm.RESET) "New password" else "Password",
                                        modifier = Modifier.fillMaxWidth(), enabled = !state.isLoading, singleLine = true,
                                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                        trailing = {
                                            SchoolOSIconButton(onClick = { passwordVisible = !passwordVisible }) {
                                                SchoolOSActionIcon(
                                                    if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                    if (passwordVisible) "Hide password" else "Show password")
                                            }
                                        })
                                }
                            }
                        }
                        Spacer(Modifier.height(SchoolOSSpace.xl))
                        state.errorMessage?.let {
                            SchoolOSErrorBanner(it)
                            Spacer(Modifier.height(SchoolOSSpace.md))
                        }
                        state.notice?.let {
                            Surface(Modifier.fillMaxWidth(), shape = SchoolOSShape.control, color = scheme.primaryContainer) {
                                Text(it, Modifier.padding(SchoolOSSpace.md), style = MaterialTheme.typography.bodyMedium,
                                    color = scheme.onPrimaryContainer)
                            }
                            Spacer(Modifier.height(SchoolOSSpace.md))
                        }
                        CompositionLocalProvider(LocalSchoolOSFullWidthAction provides true,
                            LocalSchoolOSFooterPrimary provides true) {
                            SchoolOSButton(onClick = viewModel::submit, enabled = !state.isLoading, fullWidth = true) {
                                if (state.isLoading) CircularProgressIndicator(
                                    modifier = Modifier.size(SchoolOSSize.buttonIcon),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = SchoolOSSize.progressStroke)
                                else Text(action)
                            }
                        }
                        Spacer(Modifier.height(SchoolOSSpace.sm))
                        SchoolOSCenteredAction {
                            if (twoFactorPending) {
                                SchoolOSTextButton({ viewModel.cancelTwoFactor() }, enabled = !state.isLoading) { Text("Back to sign in") }
                            } else if (state.form == AuthForm.LOGIN) {
                                SchoolOSTextButton({ viewModel.form(AuthForm.FORGOT) }, enabled = !state.isLoading) { Text("Forgot password?") }
                                SchoolOSTextButton({ viewModel.form(AuthForm.REGISTER) }, enabled = !state.isLoading) { Text("Register a school") }
                            } else {
                                SchoolOSTextButton({ viewModel.form(AuthForm.LOGIN) }, enabled = !state.isLoading) { Text("Back to sign in") }
                            }
                            if (!twoFactorPending && state.form == AuthForm.FORGOT) {
                                SchoolOSTextButton({ viewModel.form(AuthForm.RESET) }, enabled = !state.isLoading) { Text("I have a reset token") }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(SchoolOSSpace.lg))
            Text("Protected by reCAPTCHA. Google Privacy Policy and Terms of Service apply.",
                style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            SchoolOSActionGroup {
                SchoolOSTextButton({ uri.openUri("https://policies.google.com/privacy") }) { Text("Privacy") }
                SchoolOSTextButton({ uri.openUri("https://policies.google.com/terms") }) { Text("Terms") }
                SchoolOSTextButton({ legalOpen = true }) { Text("Legal & privacy") }
            }
            state.challenge?.let { challenge ->
                key(challenge.id) {
                    RecaptchaV3Host(challenge, Modifier.fillMaxWidth().height(SchoolOSSize.touch)) {
                        viewModel.captcha(challenge.id, it)
                    }
                }
            }
        }
    }
}
