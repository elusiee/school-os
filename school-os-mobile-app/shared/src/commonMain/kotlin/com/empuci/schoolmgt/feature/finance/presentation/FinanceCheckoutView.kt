package com.empuci.schoolmgt.feature.finance.presentation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** No application tokens or JavaScript bridge are injected into checkout. */
@Composable
internal expect fun FinanceCheckoutView(url: String, modifier: Modifier, onError: (String) -> Unit)
