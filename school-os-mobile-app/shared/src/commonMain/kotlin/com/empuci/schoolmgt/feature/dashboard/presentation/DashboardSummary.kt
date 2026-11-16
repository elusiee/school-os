package com.empuci.schoolmgt.feature.dashboard.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Text
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.network.*
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.serialization.json.*
import org.koin.compose.viewmodel.koinViewModel

data class DashboardTotals(val users: Long?, val students: Long?, val campuses: Long? = null)
class DashboardSummaryApi(private val client: AuthenticatedSchoolApiClient) {
 suspend fun read(): DashboardTotals {
  val root = Json.parseToJsonElement(client.get("/dashboard/summary", SchoolRequestScope.ORGANIZATION).bodyAsText()).jsonObject
  // Count the school's real campuses. The session only lists campuses the person holds a campus-specific role on,
  // which is none for a school-wide owner. A person without permission to view campuses falls back to that list.
  val campuses = try { Json.parseToJsonElement(client.get("/branches", SchoolRequestScope.ORGANIZATION).bodyAsText()).jsonArray.size.toLong() }
   catch (e: CancellationException) { throw e } catch (_: Exception) { null }
  return DashboardTotals(root["users"]?.jsonPrimitive?.longOrNull, root["students"]?.jsonPrimitive?.longOrNull, campuses)
 }
}
class DashboardSummaryRepository(private val api: DashboardSummaryApi) { suspend fun read() = api.read() }
data class DashboardSummaryState(val totals: DashboardTotals? = null, val loading: Boolean = false, val error: String? = null)
class DashboardSummaryViewModel(private val repository: DashboardSummaryRepository, sessions: SessionManager): ViewModel() {
 private val mutable = MutableStateFlow(DashboardSummaryState()); val state: StateFlow<DashboardSummaryState> = mutable
 private var job: Job? = null; private var generation = 0
 init { viewModelScope.launch { combine(sessions.state, sessions.activeBranchId) { session, branch -> session to branch }.collect { generation++; job?.cancel(); mutable.value = DashboardSummaryState(); refresh() } } }
 fun refresh() {
  if(mutable.value.loading) return
  val current = generation; mutable.value = mutable.value.copy(loading = true, error = null)
  job = viewModelScope.launch { try { val result = repository.read(); if(current == generation) mutable.value = DashboardSummaryState(totals = result) } catch(e: CancellationException) { throw e } catch(e: Exception) { if(current == generation) mutable.value = DashboardSummaryState(error = e.message ?: "School totals are unavailable.") } }
 }
}
@Composable internal fun DashboardSummaryCard(vm: DashboardSummaryViewModel = koinViewModel()) {
 val s by vm.state.collectAsStateWithLifecycle()
 Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
  SchoolOSSectionHeader("School totals")
  if(s.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
  s.error?.let { SchoolOSErrorBanner(it); SchoolOSCenteredAction { SchoolOSTextButton(vm::refresh) { Text("Retry totals") } } }
  s.totals?.let { totals -> Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
   SchoolOSStatTile(totals.students?.toString() ?: "—", "Students", Icons.Filled.People, Modifier.weight(1f).fillMaxHeight(), accent = 0)
   SchoolOSStatTile(totals.users?.toString() ?: "—", "Users", Icons.Filled.Person, Modifier.weight(1f).fillMaxHeight(), accent = 2)
  } }
 }
}
