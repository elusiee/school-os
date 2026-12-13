package com.empuci.schoolmgt.feature.auth.presentation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
    var passwordVisible by remember(state.form, state.discoveryStage) { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    val twoFactorPending = state.form == AuthForm.LOGIN && state.twoFactorChallengeToken != null
    val title = when {
        twoFactorPending -> "Two-factor verification"
        state.form == AuthForm.REGISTER -> "Register your school"
        state.form == AuthForm.FORGOT -> "Forgot password"
        state.form == AuthForm.RESET -> "Reset password"
        state.discoveryStage == DiscoveryStage.EMAIL -> "Sign in"
        state.discoveryStage == DiscoveryStage.CODE -> "Verify your email"
        state.discoveryStage == DiscoveryStage.SCHOOL_SELECT -> "Choose your school"
        state.discoveryStage == DiscoveryStage.SCHOOL_FINDER -> "Find your school"
        state.discoveryStage == DiscoveryStage.DIRECT_LOGIN -> "Sign in to ${state.selectedSchoolName ?: "your school"}"
        state.discoveryStage == DiscoveryStage.PASSWORD -> "Sign in to ${state.selectedSchoolName ?: "your school"}"
        else -> "Welcome back"
    }
    val subtitle = when {
        twoFactorPending -> "Enter the code from your authenticator app, or a recovery code"
        state.form == AuthForm.REGISTER -> "Create your school workspace in minutes"
        state.form == AuthForm.FORGOT -> "We will email you reset instructions"
        state.form == AuthForm.RESET -> "Enter your token and choose a new password"
        state.discoveryStage == DiscoveryStage.EMAIL -> "Enter your email and we'll help you find your school"
        state.discoveryStage == DiscoveryStage.CODE -> "Enter the 6-digit code sent to your email"
        state.discoveryStage == DiscoveryStage.SCHOOL_SELECT -> "Select the school you want to sign in to"
        state.discoveryStage == DiscoveryStage.SCHOOL_FINDER -> "Type your school name and we'll build its school address"
        state.discoveryStage == DiscoveryStage.DIRECT_LOGIN -> "Enter your email and password for this school"
        state.discoveryStage == DiscoveryStage.PASSWORD -> "Enter your password for this school account"
        else -> "Sign in to your school workspace"
    }
    val action = when {
        twoFactorPending -> "VERIFY CODE"
        state.form == AuthForm.REGISTER -> "REGISTER SCHOOL"
        state.form == AuthForm.FORGOT -> "SEND RESET INSTRUCTIONS"
        state.form == AuthForm.RESET -> "RESET PASSWORD"
        state.discoveryStage == DiscoveryStage.EMAIL -> "CONTINUE"
        state.discoveryStage == DiscoveryStage.CODE -> "VERIFY EMAIL"
        state.discoveryStage == DiscoveryStage.SCHOOL_SELECT -> "CONTINUE"
        state.discoveryStage == DiscoveryStage.SCHOOL_FINDER -> "CONTINUE"
        state.discoveryStage == DiscoveryStage.DIRECT_LOGIN -> "SIGN IN"
        state.discoveryStage == DiscoveryStage.PASSWORD -> "SIGN IN"
        else -> "SIGN IN"
    }
    val scheme = MaterialTheme.colorScheme
    val (heroBrush, heroInk) = schoolOSHeroPalette()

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
                    Column(
                        Modifier.fillMaxWidth().background(heroBrush).schoolOSGlow(heroInk)
                            .padding(horizontal = SchoolOSSpace.xl, vertical = SchoolOSSpace.xl + SchoolOSSpace.sm),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            Modifier.size(64.dp).clip(SchoolOSShape.card).background(heroInk.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.School, contentDescription = null, modifier = Modifier.size(34.dp), tint = heroInk)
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
                            if (state.form == AuthForm.LOGIN && !twoFactorPending) {
                                DiscoveryLoginFields(state = state, viewModel = viewModel, passwordVisible = passwordVisible, onTogglePassword = { passwordVisible = !passwordVisible })
                            } else if (twoFactorPending) {
                                SelectedSchoolHeader(state)
                                SchoolOSTextField(
                                    state.twoFactorCode,
                                    { value -> viewModel.edit { it.copy(twoFactorCode = value) } },
                                    "Verification code", modifier = Modifier.fillMaxWidth(), enabled = !state.isLoading,
                                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                                )
                            } else {
                                LegacyAuthFields(state = state, viewModel = viewModel, passwordVisible = passwordVisible, onTogglePassword = { passwordVisible = !passwordVisible })
                            }
                        }

                        Spacer(Modifier.height(SchoolOSSpace.xl))
                        state.errorMessage?.let {
                            SchoolOSErrorBanner(it)
                            Spacer(Modifier.height(SchoolOSSpace.md))
                        }
                        state.notice?.let {
                            Surface(Modifier.fillMaxWidth(), shape = SchoolOSShape.control, color = scheme.primaryContainer) {
                                Text(it, Modifier.padding(SchoolOSSpace.md), style = MaterialTheme.typography.bodyMedium, color = scheme.onPrimaryContainer)
                            }
                            Spacer(Modifier.height(SchoolOSSpace.md))
                        }
                        if (state.needsEmailVerification && state.form == AuthForm.LOGIN && state.discoveryStage == DiscoveryStage.PASSWORD) {
                            CompositionLocalProvider(LocalSchoolOSFullWidthAction provides true) {
                                SchoolOSOutlinedButton(onClick = viewModel::resendVerification, enabled = !state.isLoading, fullWidth = true) {
                                    Text("Resend verification email")
                                }
                            }
                            state.resendNotice?.let {
                                Spacer(Modifier.height(SchoolOSSpace.xs))
                                Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                            }
                            Spacer(Modifier.height(SchoolOSSpace.md))
                        }

                        val showPrimaryAction = !(state.form == AuthForm.LOGIN && state.discoveryStage == DiscoveryStage.SCHOOL_SELECT && state.discoveredSchools.isNotEmpty())
                        if (showPrimaryAction) {
                            CompositionLocalProvider(LocalSchoolOSFullWidthAction provides true, LocalSchoolOSFooterPrimary provides true) {
                                SchoolOSButton(onClick = viewModel::submit, enabled = !state.isLoading, fullWidth = true) {
                                    if (state.isLoading) CircularProgressIndicator(
                                        modifier = Modifier.size(SchoolOSSize.buttonIcon),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = SchoolOSSize.progressStroke)
                                    else Text(action)
                                }
                            }
                        }
                        Spacer(Modifier.height(SchoolOSSpace.sm))
                        SchoolOSCenteredAction {
                            if (twoFactorPending) {
                                SchoolOSTextButton({ viewModel.cancelTwoFactor() }, enabled = !state.isLoading) { Text("Back to sign in") }
                            } else if (state.form == AuthForm.LOGIN) {
                                when (state.discoveryStage) {
                                    DiscoveryStage.EMAIL -> {
                                        SchoolOSTextButton({ viewModel.openSchoolFinder() }, enabled = !state.isLoading) { Text("Know your school address? Find your school") }
                                        SchoolOSTextButton({ viewModel.form(AuthForm.FORGOT) }, enabled = !state.isLoading) { Text("Forgot password?") }
                                        SchoolOSTextButton({ viewModel.form(AuthForm.REGISTER) }, enabled = !state.isLoading) { Text("Register a school") }
                                    }
                                    DiscoveryStage.CODE, DiscoveryStage.SCHOOL_SELECT -> {
                                        SchoolOSTextButton({ viewModel.restartDiscovery() }, enabled = !state.isLoading) { Text("Start over") }
                                    }
                                    DiscoveryStage.SCHOOL_FINDER -> {
                                        SchoolOSTextButton({ viewModel.restartDiscovery() }, enabled = !state.isLoading) { Text("Back to email sign-in") }
                                    }
                                    DiscoveryStage.DIRECT_LOGIN -> {
                                        SchoolOSTextButton({ viewModel.openSchoolFinder() }, enabled = !state.isLoading) { Text("Find a different school") }
                                        SchoolOSTextButton({ viewModel.restartDiscovery() }, enabled = !state.isLoading) { Text("Use email discovery") }
                                    }
                                    DiscoveryStage.PASSWORD -> {
                                        SchoolOSTextButton({ viewModel.restartDiscovery() }, enabled = !state.isLoading) { Text("Use a different email") }
                                    }
                                }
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

@Composable
private fun DiscoveryLoginFields(state: AuthFormState, viewModel: LoginViewModel, passwordVisible: Boolean, onTogglePassword: () -> Unit) {
    when (state.discoveryStage) {
        DiscoveryStage.EMAIL -> {
            SchoolOSTextField(
                state.email,
                { value -> viewModel.edit { it.copy(email = value) } },
                "Email", modifier = Modifier.fillMaxWidth(), enabled = !state.isLoading,
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
            )
        }
        DiscoveryStage.CODE -> {
            SchoolOSTextField(
                state.discoveryCode,
                { value -> viewModel.edit { it.copy(discoveryCode = value.filter { c -> c.isDigit() }.take(6)) } },
                "Verification code", modifier = Modifier.fillMaxWidth(), enabled = !state.isLoading,
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
        }
        DiscoveryStage.SCHOOL_SELECT -> {
            if (state.discoveredSchools.isEmpty()) {
                Text("No active school accounts were found for this email address.", style = MaterialTheme.typography.bodyMedium)
            } else {
                state.discoveredSchools.forEach { school ->
                    SchoolChoiceCard(
                        name = school.schoolName,
                        slug = school.schoolSlug,
                        enabled = !state.isLoading,
                        onClick = { viewModel.selectDiscoveredSchool(school) }
                    )
                }
            }
        }
        DiscoveryStage.SCHOOL_FINDER -> {
            SchoolOSTextField(
                state.finderSchoolName,
                { value -> viewModel.onFinderSchoolNameChanged(value) },
                "School name", modifier = Modifier.fillMaxWidth(), enabled = !state.isLoading, singleLine = true
            )
            SchoolOSTextField(
                state.schoolSlug,
                { /* read-only: auto-built from school name */ },
                "School address (auto-built)", modifier = Modifier.fillMaxWidth(), enabled = false, singleLine = true
            )
            Text(
                "We build this from the school name. You can't edit it here.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        DiscoveryStage.DIRECT_LOGIN -> {
            SelectedSchoolHeader(state)
            SchoolOSTextField(
                state.email,
                { value -> viewModel.edit { it.copy(email = value) } },
                "Email", modifier = Modifier.fillMaxWidth(), enabled = !state.isLoading,
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
            )
            SchoolOSTextField(
                state.password,
                { value -> viewModel.edit { it.copy(password = value) } },
                "Password", modifier = Modifier.fillMaxWidth(), enabled = !state.isLoading, singleLine = true,
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailing = {
                    SchoolOSIconButton(onClick = onTogglePassword) {
                        SchoolOSActionIcon(
                            if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            if (passwordVisible) "Hide password" else "Show password")
                    }
                })
        }
        DiscoveryStage.PASSWORD -> {
            SelectedSchoolHeader(state)
            SchoolOSTextField(
                state.password,
                { value -> viewModel.edit { it.copy(password = value) } },
                "Password", modifier = Modifier.fillMaxWidth(), enabled = !state.isLoading, singleLine = true,
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailing = {
                    SchoolOSIconButton(onClick = onTogglePassword) {
                        SchoolOSActionIcon(
                            if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            if (passwordVisible) "Hide password" else "Show password")
                    }
                })
        }
    }
}

@Composable
private fun SelectedSchoolHeader(state: AuthFormState) {
    val name = state.selectedSchoolName ?: return
    Surface(shape = SchoolOSShape.control, color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(Modifier.fillMaxWidth().padding(SchoolOSSpace.md), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(SchoolOSShape.card).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                Text(name.trim().firstOrNull()?.uppercase() ?: "S", color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Spacer(Modifier.width(SchoolOSSpace.md))
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleSmall)
                Text(state.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SchoolChoiceCard(name: String, slug: String, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick),
        shape = SchoolOSShape.control,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(SchoolOSSize.hairline, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(Modifier.fillMaxWidth().padding(SchoolOSSpace.md), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(SchoolOSShape.card).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                Text(name.trim().firstOrNull()?.uppercase() ?: "S", color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Spacer(Modifier.width(SchoolOSSpace.md))
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleSmall)
                Text(slug, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("Continue", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        }
    }
}

private fun slugifySchoolNameUi(name: String): String {
    return name.trim()
        .lowercase()
        .replace(Regex("['’`]"), "")
        .replace(Regex("[^a-z0-9]+"), "-")
        .replace(Regex("^-+|-+$"), "")
}

@Composable
private fun LegacyAuthFields(state: AuthFormState, viewModel: LoginViewModel, passwordVisible: Boolean, onTogglePassword: () -> Unit) {
    if (state.form == AuthForm.REGISTER) {
        SchoolOSTextField(state.organizationName, { value -> viewModel.edit { it.copy(organizationName = value, schoolSlug = slugifySchoolNameUi(value)) } }, "School name", enabled = !state.isLoading, singleLine = true)
        SchoolOSTextField(state.schoolSlug,
            { /* read-only during registration */ },
            "School address (auto-built)", modifier = Modifier.fillMaxWidth(),
            enabled = false, singleLine = true)
        SchoolOSTextField(state.organizationEmail, { value -> viewModel.edit { it.copy(organizationEmail = value) } }, "School email", enabled = !state.isLoading, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
        SchoolOSTextField(state.firstName, { value -> viewModel.edit { it.copy(firstName = value) } }, "Owner first name", enabled = !state.isLoading, singleLine = true)
        SchoolOSTextField(state.lastName, { value -> viewModel.edit { it.copy(lastName = value) } }, "Owner last name", enabled = !state.isLoading, singleLine = true)
    } else {
        SchoolOSTextField(state.schoolSlug,
            { value -> viewModel.edit { it.copy(schoolSlug = value) } },
            "School Identifier", modifier = Modifier.fillMaxWidth(),
            enabled = !state.isLoading, singleLine = true)
    }
    if (state.form != AuthForm.RESET) {
        SchoolOSTextField(state.email, { value -> viewModel.edit { it.copy(email = value) } }, if (state.form == AuthForm.REGISTER) "Owner email" else "Email", modifier = Modifier.fillMaxWidth(), enabled = !state.isLoading, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
    }
    if (state.form == AuthForm.RESET) {
        SchoolOSTextField(state.resetToken, { value -> viewModel.edit { it.copy(resetToken = value) } }, "Reset token from email", enabled = !state.isLoading)
    }
    if (state.form != AuthForm.FORGOT) {
        SchoolOSTextField(state.password, { value -> viewModel.edit { it.copy(password = value) } }, if (state.form == AuthForm.RESET) "New password" else "Password", modifier = Modifier.fillMaxWidth(), enabled = !state.isLoading, singleLine = true,
            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            trailing = {
                SchoolOSIconButton(onClick = onTogglePassword) {
                    SchoolOSActionIcon(if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility, if (passwordVisible) "Hide password" else "Show password")
                }
            })
    }
}
