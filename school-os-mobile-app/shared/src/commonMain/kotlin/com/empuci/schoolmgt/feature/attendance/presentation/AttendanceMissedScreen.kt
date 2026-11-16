package com.empuci.schoolmgt.feature.attendance.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import com.empuci.schoolmgt.core.network.AuthenticatedSchoolApiClient
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import com.empuci.schoolmgt.feature.attendance.data.AttendanceInsightsApi
import com.empuci.schoolmgt.feature.attendance.data.MissedAttendance
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/** Lists students with missed attendance (GET /attendance/missed), newest first. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun AttendanceMissedRoute(daily: AttendanceUiState, onBack: () -> Unit) {
    val apiClient: AuthenticatedSchoolApiClient = koinInject()
    val api = remember(apiClient) { AttendanceInsightsApi(apiClient) }
    val scope = rememberCoroutineScope()
    val branch = daily.branchId
    var rows by remember(branch) { mutableStateOf<List<MissedAttendance>>(emptyList()) }
    var page by remember(branch) { mutableStateOf(0) }
    var more by remember(branch) { mutableStateOf(false) }
    var loading by remember(branch) { mutableStateOf(false) }
    var loaded by remember(branch) { mutableStateOf(false) }
    var failure by remember(branch) { mutableStateOf<String?>(null) }

    fun load(next: Boolean) {
        if (loading || branch == null) return
        scope.launch {
            loading = true; failure = null
            try {
                val result = api.missed(if (next) page + 1 else 0)
                rows = if (next) (rows + result.rows).distinctBy { it.studentProfileId + it.date } else result.rows
                page = result.page; more = result.more; loaded = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failure = e.message ?: "Could not load missed attendance"
            } finally {
                loading = false
            }
        }
    }
    LaunchedEffect(branch) { if (branch != null) load(false) }
    BackHandler { onBack() }

    SchoolOSScreen("Missed attendance", onBack, subtitle = "Students with missed attendance",
        actions = { SchoolOSIconAction(onClick = { load(false) }, enabled = !loading && branch != null, description = "Refresh", icon = Icons.Default.Refresh) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(SchoolOSSpace.screen), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
            if (branch == null) item { SchoolOSStateCard("Select a campus", "Choose a campus on Home to see missed attendance.") }
            if (loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            failure?.let { message -> item { SchoolOSErrorBanner(message) } }
            if (loaded && rows.isEmpty() && failure == null) item {
                SchoolOSEmptyState("Nothing missed", "No missed attendance has been recorded for this campus.")
            }
            items(rows, key = { it.studentProfileId + it.date }) { row ->
                SchoolOSPersonRow(row.studentName,
                    subtitle = listOfNotNull(row.classSectionName, row.admissionNumber, row.date?.let { AttendanceCalendar.friendly(it) }).joinToString("  ·  "),
                    status = row.status?.lowercase()?.replaceFirstChar { it.uppercase() }, statusKind = SchoolOSStatus.Warning)
            }
            if (more) item { SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = { load(true) }, enabled = !loading) { Text("Load more") } } }
        }
    }
}
