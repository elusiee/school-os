package com.empuci.schoolmgt.feature.onboarding

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.empuci.schoolmgt.core.security.permissionName
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*

/** Lets the Home screen and Profile show the guide without threading parameters through every layer. */
val LocalGuideCard = staticCompositionLocalOf<(@Composable () -> Unit)?> { null }
val LocalOpenGuide = staticCompositionLocalOf<(() -> Unit)?> { null }

private fun statusIcon(status: StepStatus): ImageVector = when (status) {
    StepStatus.DONE -> Icons.Default.CheckCircle
    StepStatus.READY -> Icons.Default.PlayArrow
    StepStatus.SKIPPED -> Icons.Default.Info
    StepStatus.WAITING, StepStatus.NO_ACCESS -> Icons.Default.Lock
}

@Composable
private fun StatusPill(step: GuideStep, status: StepStatus, isNext: Boolean) {
    when (status) {
        StepStatus.DONE -> SchoolOSStatusPill("Done", SchoolOSStatus.Success)
        StepStatus.SKIPPED -> SchoolOSStatusPill("Skipped", SchoolOSStatus.Neutral)
        StepStatus.READY -> SchoolOSStatusPill(if (isNext) "Next" else if (step.optional) "Optional" else "Ready", if (isNext) SchoolOSStatus.Warning else SchoolOSStatus.Neutral)
        StepStatus.WAITING -> SchoolOSStatusPill("Waiting", SchoolOSStatus.Neutral)
        StepStatus.NO_ACCESS -> SchoolOSStatusPill("No access", SchoolOSStatus.Neutral)
    }
}

/** Progress card shown at the top of Home until the required steps are finished. */
@Composable
fun GuideHomeCard(state: GuideState, onContinue: (GuideStep?) -> Unit, onOpenGuide: () -> Unit, onHide: () -> Unit) {
    SchoolOSCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
            SchoolOSIconTile(Icons.Default.CheckCircle, accent = 4)
            Column(Modifier.weight(1f)) {
                Text("Set up your school", style = MaterialTheme.typography.titleMedium)
                Text("${state.requiredDone} of ${state.required.size} essential steps done", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SchoolOSIconAction(onClick = onHide, description = "Hide setup guide", icon = Icons.Default.Close)
        }
        Spacer(Modifier.height(SchoolOSSpace.md))
        LinearProgressIndicator(progress = { state.requiredDone.toFloat() / state.required.size.coerceAtLeast(1) }, modifier = Modifier.fillMaxWidth())
        val next = state.next
        if (next != null) {
            Spacer(Modifier.height(SchoolOSSpace.sm))
            Text("Next: ${next.title}", style = MaterialTheme.typography.labelLarge)
            Text(next.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(SchoolOSSpace.md))
        SchoolOSActionRow {
            SchoolOSButton(onClick = { onContinue(next) }, modifier = Modifier.weight(1f)) { Text(if (next == null) "Open guide" else "Continue") }
            SchoolOSOutlinedButton(onClick = onOpenGuide, modifier = Modifier.weight(1f)) { Text("All steps") }
        }
    }
}

@Composable
fun GuideWelcomeDialog(onStart: () -> Unit, onLater: () -> Unit) {
    AlertDialog(onDismissRequest = onLater,
        title = { Text("Welcome! Let's set up your school") },
        text = {
            Text("Your school account is ready. This guide takes you through the essentials in the right order: your campus, the school year and terms, classes and subjects, roles and staff, then students.\n\nIt checks your progress automatically and stays with you while you work. You can leave and come back any time from Home or Profile.")
        },
        dismissButton = { SchoolOSTextButton(onClick = onLater) { Text("Later") } },
        confirmButton = { SchoolOSButton(onClick = onStart) { Text("Start the guide") } })
}

/** Slim bar that stays above whatever screen the person is working in while a step is active. */
@Composable
fun GuideCoachBar(state: GuideState, onHowTo: () -> Unit, onDone: () -> Unit, onCheck: () -> Unit, onClose: () -> Unit, onNext: (GuideStep) -> Unit) {
    val id = state.active ?: return
    val step = guideStep(id) ?: return
    val number = GUIDE_STEPS.indexOfFirst { it.id == id } + 1
    val done = state.isDone(id)
    val next = state.next
    Surface(color = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = SchoolOSSpace.lg, vertical = SchoolOSSpace.sm),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs)) {
            Column(Modifier.weight(1f)) {
                Text("Setup guide · step $number of ${GUIDE_STEPS.size}", style = MaterialTheme.typography.labelSmall)
                Text(if (done) "Done: ${step.title}" else step.title, style = MaterialTheme.typography.titleSmall, maxLines = 2)
            }
            if (done && next != null) SchoolOSTextButton(onClick = { onNext(next) }) { Text("Next step") }
            else if (!done) {
                SchoolOSTextButton(onClick = onHowTo) { Text("How to") }
                SchoolOSTextButton(onClick = onDone) { Text("I'm done") }
                SchoolOSIconAction(onClick = onCheck, enabled = !state.checking, description = "Check my progress", icon = Icons.Default.Refresh)
            }
            SchoolOSIconAction(onClick = onClose, description = "Close the guide bar", icon = Icons.Default.Close)
        }
    }
}

@Composable
fun OnboardingRoute(state: GuideState, vm: OnboardingViewModel, onBack: () -> Unit, onGo: (GuideStep) -> Unit) {
    var sheet by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { vm.refresh() }
    SchoolOSScreen("Setup guide", onBack = onBack, subtitle = "Get your school ready, one step at a time",
        actions = { SchoolOSIconAction(onClick = vm::refresh, enabled = !state.checking, description = "Check my progress", icon = Icons.Default.Refresh) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(SchoolOSSpace.screen),
            verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs)) {
            if (state.checking) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            item {
                SchoolOSHeroCard {
                    Text(if (state.allRequiredDone) "You're all set" else "${state.requiredDone} of ${state.required.size}", style = MaterialTheme.typography.headlineMedium)
                    Text(if (state.allRequiredDone) "The essentials are done. Optional steps are below." else "essential steps completed", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(SchoolOSSpace.md))
                    LinearProgressIndicator(progress = { state.requiredDone.toFloat() / state.required.size.coerceAtLeast(1) }, modifier = Modifier.fillMaxWidth(),
                        color = LocalContentColor.current, trackColor = LocalContentColor.current.copy(alpha = 0.25f))
                    state.next?.let { next ->
                        Spacer(Modifier.height(SchoolOSSpace.md))
                        Text("Next: ${next.title}", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(SchoolOSSpace.sm))
                        SchoolOSOutlinedButton(onClick = { sheet = next.id }) { Text("See how") }
                    }
                }
            }
            if (state.cardHidden) item {
                SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = vm::showCard) { Text("Show the guide card on Home again") } }
            }
            if (state.isDone("campus") && !state.hasCampus) item {
                SchoolOSStateCard("Select your campus", "Your campus exists. Choose it on Home so the next steps can work inside it.")
            }
            GuidePhase.entries.forEach { phase ->
                item(key = "phase-${phase.name}") {
                    Spacer(Modifier.height(SchoolOSSpace.md))
                    SchoolOSSectionHeading(phase.title, phase.blurb)
                }
                items(GUIDE_STEPS.filter { it.phase == phase }, key = { it.id }) { step ->
                    val status = state.status(step)
                    val subtitle = when (status) {
                        StepStatus.WAITING -> "Finish first: " + step.needs.filter { !(state.isDone(it) || it in state.skipped) }.mapNotNull { guideStep(it)?.title }.joinToString(", ")
                        StepStatus.NO_ACCESS -> "Your role cannot open this. Ask a school administrator."
                        else -> (if (step.optional) "Optional · " else "") + step.summary
                    }
                    SchoolOSListRow(step.title, subtitle, icon = statusIcon(status), onClick = { sheet = step.id },
                        trailing = { StatusPill(step, status, step.id == state.next?.id) })
                }
            }
        }
    }
    sheet?.let { id ->
        guideStep(id)?.let { step -> GuideStepSheet(step, state, vm, onClose = { sheet = null }, onGo = { sheet = null; onGo(step) }) }
    }
}

@Composable
fun GuideStepSheet(step: GuideStep, state: GuideState, vm: OnboardingViewModel, onClose: () -> Unit, onGo: () -> Unit) {
    val status = state.status(step)
    SchoolOSSheet(step.title, onClose) {
        Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm), verticalAlignment = Alignment.CenterVertically) {
            StatusPill(step, status, step.id == state.next?.id)
            Text(if (step.autoDetect) "Checked automatically" else "Confirm when you finish", style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(step.why, style = MaterialTheme.typography.bodyMedium)
        SchoolOSFormSection("What to do") {
            step.how.forEachIndexed { index, line ->
                Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                    Text("${index + 1}.", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(line, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        if (step.tips.isNotEmpty()) SchoolOSCard {
            Text("Good to know", style = MaterialTheme.typography.labelLarge)
            step.tips.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        if (step.id == "roles") StarterRolesCard(state, vm)
        when (status) {
            StepStatus.WAITING -> Text("Finish the earlier steps first: " +
                step.needs.filter { !(state.isDone(it) || it in state.skipped) }.mapNotNull { guideStep(it)?.title }.joinToString(", "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            StepStatus.NO_ACCESS -> Text("Your role does not include access to ${step.targetLabel.removePrefix("Open ")}. Ask a school administrator to do this step or to give you access.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            else -> Unit
        }
        SchoolOSCenteredAction {
            if (status == StepStatus.READY || status == StepStatus.SKIPPED) SchoolOSButton(onClick = onGo) { Text(step.targetLabel) }
            if (status == StepStatus.DONE) SchoolOSOutlinedButton(onClick = { vm.reopen(step.id); onClose() }) { Text("Mark as not done") }
            else {
                SchoolOSOutlinedButton(onClick = { vm.confirm(step.id); onClose() }) { Text("I've already done this") }
                if (step.optional && status != StepStatus.SKIPPED) SchoolOSTextButton(onClick = { vm.skip(step.id); onClose() }) { Text("Skip for now") }
            }
        }
    }
}

/** One-tap creation of the standard school roles, with the exact permissions each one gets shown first. */
@Composable
private fun StarterRolesCard(state: GuideState, vm: OnboardingViewModel) {
    var picked by remember { mutableStateOf(STARTER_ROLES.map { it.name }.toSet()) }
    var showing by remember { mutableStateOf<String?>(null) }
    SchoolOSFormSection("Starter roles", description = "Create the usual school roles in one tap. Each gets the permissions it needs to work, including the ones the server requires behind the scenes. You can edit them afterwards.") {
        STARTER_ROLES.forEach { role ->
            val codes = remember(role.name) { role.permissionCodes() }
            SchoolOSSwitchRow(role.name, role.name in picked, { on -> picked = if (on) picked + role.name else picked - role.name },
                description = role.description + "  (${codes.size} permissions)", enabled = !state.busy)
            if (showing == role.name) Text(codes.joinToString(", ") { permissionName(it) }, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            SchoolOSTextButton(onClick = { showing = if (showing == role.name) null else role.name }) { Text(if (showing == role.name) "Hide permissions" else "See permissions") }
        }
        state.error?.let { SchoolOSErrorBanner(it) }
        state.notice?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary) }
        SchoolOSCenteredAction {
            SchoolOSButton(onClick = { vm.createStarterRoles(picked) }, enabled = !state.busy && picked.isNotEmpty()) {
                Text(if (state.busy) "Creating…" else "Create selected roles")
            }
        }
    }
}
