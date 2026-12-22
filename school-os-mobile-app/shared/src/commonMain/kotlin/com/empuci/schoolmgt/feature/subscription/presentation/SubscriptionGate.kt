package com.empuci.schoolmgt.feature.subscription.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel

/**
 * One organization subscription covers every signed-in user of that school,
 * parents included. While it is inactive, school workspace screens stay closed.
 */
@Composable
fun SubscriptionGate(content: @Composable () -> Unit) {
    val vm: SubscriptionViewModel = koinViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.loadCurrent() }

    when {
        !state.checked && state.error == null -> {
            Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
        }
        state.active -> content()
        !state.explicitlyInactive -> content()
        else -> SubscriptionRestricted(
            state.current?.status ?: state.error ?: "No active subscription",
            state.polling,
            state.payments.any { it.isPending() }
        ) { vm.loadCurrent(); vm.startPolling() }
    }
}

@Composable
private fun SubscriptionRestricted(status: String, polling: Boolean, pendingPayment: Boolean, onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Subscription required", style = MaterialTheme.typography.headlineSmall)
        Text(status, style = MaterialTheme.typography.bodyMedium)
        if (polling && pendingPayment) {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Text("Checking your payment…", style = MaterialTheme.typography.bodySmall)
            }
        }
        Text(
            "Ask your school owner to renew or upgrade the school plan. Payment settings and school modules stay locked while the subscription is inactive.",
            style = MaterialTheme.typography.bodySmall
        )
        Button(onClick = onRetry) { Text("Try again") }
    }
}
