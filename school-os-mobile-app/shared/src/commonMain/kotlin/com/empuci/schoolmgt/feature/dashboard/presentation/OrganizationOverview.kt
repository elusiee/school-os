package com.empuci.schoolmgt.feature.dashboard.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.network.AuthenticatedSchoolApiClient
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.koin.compose.viewmodel.koinViewModel

@Serializable data class OrgOverviewDto(
    val organizationId:String?=null,val organizationName:String?=null,
    val users:Long?=null,val students:Long?=null,val branches:Long?=null,val classes:Long?=null,
    val classSections:Long?=null,val subjects:Long?=null,val activeTerms:Long?=null,
    val archivedUsers:Long?=null,val archivedStudents:Long?=null,
    val currentSession: SessionSummaryDto?=null,
    val studentsByBranch: List<BranchDistributionDto> = emptyList(),
    val recentTerms: List<TermSummaryDto> = emptyList(),
    val alerts: List<String> = emptyList(),
)
@Serializable data class SessionSummaryDto(val id:String?=null,val name:String?=null,val startDate:String?=null,val endDate:String?=null,val activeTerm:String?=null)
@Serializable data class BranchDistributionDto(val id:String?=null,val name:String?=null,val students:Long?=null,val isDefault:Boolean?=null)
@Serializable data class TermSummaryDto(val id:String?=null,val name:String?=null,val status:String?=null,val sessionName:String?=null,val startDate:String?=null,val endDate:String?=null)

class OrganizationOverviewApi(private val client: AuthenticatedSchoolApiClient) {
    private val json = Json { ignoreUnknownKeys = true }
    suspend fun read(): OrgOverviewDto = json.decodeFromString(client.get("/dashboard/organization-overview", SchoolRequestScope.ORGANIZATION).bodyAsText())
}

data class OrganizationOverviewState(val data: OrgOverviewDto? = null, val loading: Boolean = false, val error: String? = null)
class OrganizationOverviewViewModel(private val api: OrganizationOverviewApi): ViewModel() {
    private val mutable = MutableStateFlow(OrganizationOverviewState())
    val state = mutable.asStateFlow()
    init { refresh() }
    fun refresh() {
        if (mutable.value.loading) return
        mutable.value = mutable.value.copy(loading = true, error = null)
        viewModelScope.launch {
            try { mutable.value = OrganizationOverviewState(data = api.read()) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { mutable.value = OrganizationOverviewState(error = e.message ?: "Unable to load overview.") }
        }
    }
}

@Composable
fun OrganizationOverviewRoute(onBack: () -> Unit, vm: OrganizationOverviewViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = {
        SchoolOSTopBar("Organization overview", leading = { SchoolOSIconAction(onClick = onBack, description = "Back", icon = Icons.AutoMirrored.Filled.ArrowBack) }, actions = { SchoolOSIconAction(onClick = vm::refresh, enabled = !state.loading, description = "Refresh", icon = Icons.Default.Refresh) })
    }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(SchoolOSSpace.lg), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
            if (state.loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            state.error?.let { item { SchoolOSErrorBanner(it) } }
            state.data?.let { d ->
                item { SchoolOSSectionHeading(d.organizationName ?: "Organization", "Cross-campus summary") }
                item { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
                    SchoolOSStatTile((d.students ?: 0).toString(), "Students", Icons.Default.Business, Modifier.weight(1f))
                    SchoolOSStatTile((d.users ?: 0).toString(), "Users", Icons.Default.Business, Modifier.weight(1f))
                } }
                item { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
                    SchoolOSStatTile((d.branches ?: 0).toString(), "Campuses", Icons.Default.Business, Modifier.weight(1f))
                    SchoolOSStatTile((d.classSections ?: 0).toString(), "Sections", Icons.Default.Business, Modifier.weight(1f))
                } }
                d.currentSession?.let { cs -> item { SchoolOSListRow("Current session", listOfNotNull(cs.name, cs.activeTerm).joinToString(" · "), icon = Icons.Default.Business) } }
                if (d.alerts.isNotEmpty()) {
                    item { SchoolOSSectionHeading("Alerts", "${d.alerts.size}") }
                    items(d.alerts) { alert -> SchoolOSListRow(alert, "", icon = Icons.Default.Business) }
                }
                if (d.studentsByBranch.isNotEmpty()) {
                    item { SchoolOSSectionHeading("Students by campus", "${d.studentsByBranch.size}") }
                    items(d.studentsByBranch, key = { it.id ?: it.name.orEmpty() }) { b -> SchoolOSListRow(b.name ?: "Campus", "${b.students ?: 0} students" + if (b.isDefault == true) " · Default" else "", icon = Icons.Default.Business) }
                }
                if (d.recentTerms.isNotEmpty()) {
                    item { SchoolOSSectionHeading("Recent terms", "${d.recentTerms.size}") }
                    items(d.recentTerms, key = { it.id ?: it.name.orEmpty() }) { t -> SchoolOSListRow(t.name ?: "Term", listOfNotNull(t.sessionName, t.status).joinToString(" · "), icon = Icons.Default.Business) }
                }
            }
        }
    }
}
