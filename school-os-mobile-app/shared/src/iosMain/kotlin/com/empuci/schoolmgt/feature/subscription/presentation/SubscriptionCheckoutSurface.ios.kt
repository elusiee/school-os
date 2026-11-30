package com.empuci.schoolmgt.feature.subscription.presentation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * iOS keeps the user in the app: the payment reference is shown and the status is
 * polled in the background. No system browser is opened. A hosted WebView checkout
 * will replace this screen once the iOS interop component is added.
 */
@Composable
actual fun SubscriptionCheckoutSurface(
    url: String,
    reference: String,
    onFinished: () -> Unit,
    onError: (String) -> Unit
) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)
    ) {
        Text("Complete payment", style = MaterialTheme.typography.headlineSmall)
        Text("Reference: $reference", style = MaterialTheme.typography.bodyMedium)
        Text(
            "Your payment session is open. Once you have paid, the app checks the status automatically; you do not need to leave this screen.",
            style = MaterialTheme.typography.bodySmall
        )
        Button(onClick = onFinished, Modifier.fillMaxWidth()) {
            Text("I have completed payment — check status")
        }
    }
}
