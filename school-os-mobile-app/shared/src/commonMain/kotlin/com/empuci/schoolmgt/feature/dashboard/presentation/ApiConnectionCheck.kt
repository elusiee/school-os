package com.empuci.schoolmgt.feature.dashboard.presentation

import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.empuci.schoolmgt.core.network.AuthenticatedSchoolApiClient
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/** Temporary developer-only smoke test; remove when the first real feature is wired. */
@Composable
fun ApiConnectionCheck() {
    val api = koinInject<AuthenticatedSchoolApiClient>()
    val coroutineScope = rememberCoroutineScope()
    var status by remember { mutableStateOf("Not tested yet") }
    var busy by remember { mutableStateOf(false) }

    Column {
        SchoolOSOutlinedButton(enabled = !busy, onClick = {
            coroutineScope.launch {
                busy = true
                try {
                    api.get("/auth/me", SchoolRequestScope.ORGANIZATION)
                    status = "Authenticated school API: connected"
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    status = "Check failed: ${e.message ?: "Unknown error"}"
                } finally {
                    busy = false
                }
            }
        }) {
            Text(if (busy) "Checking..." else "Test authenticated API")
        }
        Spacer(Modifier.height(6.dp))
        Text(status)
    }
}
