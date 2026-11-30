package com.empuci.schoolmgt.feature.subscription.presentation

import androidx.compose.runtime.Composable

/**
 * Hosts the provider's hosted checkout inside the app. Users never leave the app;
 * when payment is submitted the caller starts automatic settlement checks.
 */
@Composable
expect fun SubscriptionCheckoutSurface(
    url: String,
    reference: String,
    onFinished: () -> Unit,
    onError: (String) -> Unit
)
