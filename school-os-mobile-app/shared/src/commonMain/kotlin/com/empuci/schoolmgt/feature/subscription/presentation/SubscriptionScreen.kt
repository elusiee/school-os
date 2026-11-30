package com.empuci.schoolmgt.feature.subscription.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.feature.subscription.data.SubscriptionPlan
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionRoute(onBack: () -> Unit, vm: SubscriptionViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.load() }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.notice) { state.notice?.let { snackbar.showSnackbar(it); vm.clearNotice() } }

    var checkoutPlan by remember { mutableStateOf<SubscriptionPlan?>(null) }

    // The hosted checkout stays inside the app; settlement is then checked automatically.
    state.checkout?.let { session ->
        SubscriptionCheckoutSurface(
            url = session.checkoutUrl.orEmpty(),
            reference = session.reference,
            onFinished = vm::checkoutFinished,
            onError = { message -> vm.reportCheckoutError(message) }
        )
        return
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Subscription & limits") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") } }
            )
        }
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text("Current plan", style = MaterialTheme.typography.titleMedium)
                val current = state.current
                if (current == null) {
                    Text("No active subscription.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(current.planName ?: "Plan unavailable", style = MaterialTheme.typography.titleLarge)
                            Text("Status: ${current.status}")
                            current.startDate?.let { Text("Started: $it") }
                            current.endDate?.let { Text("Renews / ends: $it") }
                        }
                    }
                }
            }
            item { Text("Available plans", style = MaterialTheme.typography.titleMedium) }
            if (state.plans.isEmpty()) item { Text("No plans are available yet.", style = MaterialTheme.typography.bodyMedium) }
            items(state.plans, key = { it.id }) { plan ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(plan.name, style = MaterialTheme.typography.titleMedium)
                            Text(listOfNotNull(plan.price, plan.currency, plan.billingInterval).joinToString(" / "),
                                style = MaterialTheme.typography.bodySmall)
                        }
                        Button(onClick = { checkoutPlan = plan }, enabled = !state.busy && !state.polling) { Text("Choose") }
                    }
                }
            }
            item { Text("Plan resources", style = MaterialTheme.typography.titleMedium) }
            if (state.resources.isEmpty()) item { Text("No resource limits reported.", style = MaterialTheme.typography.bodyMedium) }
            items(state.resources, key = { it.code }) { resource ->
                val detail = if (resource.type == "FLAG") (if (resource.allowed) "Included" else "Not included")
                else "Used ${resource.used ?: 0} / ${resource.limit ?: "unlimited"}"
                ListItem(headlineContent = { Text(resource.name) }, supportingContent = { Text(detail) },
                    trailingContent = { Text(if (resource.allowed) "Allowed" else "Blocked") })
            }
            item { Text("Payment history", style = MaterialTheme.typography.titleMedium) }
            if (state.polling) item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("Checking payment status automatically…", style = MaterialTheme.typography.bodySmall)
                }
            }
            if (state.payments.isEmpty()) item { Text("No subscription payments yet.", style = MaterialTheme.typography.bodyMedium) }
            items(state.payments, key = { it.id }) { payment ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(payment.reference, style = MaterialTheme.typography.titleSmall)
                        Text("${payment.amount.orEmpty()} ${payment.currency.orEmpty()} · ${payment.status} · ${payment.provider}")
                        if (payment.isPending()) {
                            Text("Payment is being checked automatically. Keep this screen open or return later.",
                                style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { vm.verify(payment.reference) },
                                enabled = !state.busy && !state.polling) { Text("Check now") }
                        }
                    }
                }
            }
            state.error?.let { error ->
                item { Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }

    checkoutPlan?.let { plan ->
        CheckoutDialog(plan, state.providers, state.busy, { checkoutPlan = null }) { months, provider, email ->
            vm.checkout(plan.id, months, provider, email)
            checkoutPlan = null
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CheckoutDialog(
    plan: SubscriptionPlan,
    providers: Map<String, String>,
    busy: Boolean,
    onClose: () -> Unit,
    onConfirm: (Int, String?, String?) -> Unit
) {
    var months by remember { mutableIntStateOf(1) }
    var provider by remember { mutableStateOf(providers.keys.firstOrNull().orEmpty()) }
    var email by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Subscribe to ${plan.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Duration: $months month(s)", style = MaterialTheme.typography.bodyMedium)
                Slider(value = months.toFloat(), onValueChange = { months = it.toInt().coerceIn(1, 12) },
                    valueRange = 1f..12f, steps = 10)
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Billing email") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
                if (providers.size > 1) {
                    Text("Provider: ${providers[provider] ?: provider}", style = MaterialTheme.typography.bodySmall)
                }
                Text("Payment opens inside the app. After paying, the status is checked automatically.",
                    style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(months, provider.ifBlank { null }, email.ifBlank { null }) }, enabled = !busy) {
                Text("Start checkout")
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } }
    )
}
