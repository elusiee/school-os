package com.empuci.schoolmgt.feature.staff.presentation

import androidx.compose.runtime.saveable.rememberSaveable
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.feature.staff.data.StaffCreateRequest
import com.empuci.schoolmgt.feature.staff.data.StaffMemberDto
import com.empuci.schoolmgt.feature.staff.data.StaffUserRoleAssignmentDto
import com.empuci.schoolmgt.feature.staff.data.StaffUpdateRequest
import com.empuci.schoolmgt.feature.forms.data.FormApi
import com.empuci.schoolmgt.feature.forms.data.FormDetailDto
import com.empuci.schoolmgt.feature.forms.data.activeFields
import com.empuci.schoolmgt.feature.forms.presentation.DynamicFieldsSection
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

private val navy: Color @Composable get() = MaterialTheme.colorScheme.onSurface
private val slate: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
private val pageColor: Color @Composable get() = MaterialTheme.colorScheme.background
private val blue: Color @Composable get() = MaterialTheme.colorScheme.primary
private val cardShape = SchoolOSShape.card

@Suppress("OPT_IN_USAGE", "OPT_IN_USAGE_ERROR")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StaffRoute(onBack: () -> Unit) {
    val vm = koinViewModel<StaffViewModel>()
    val state by vm.state.collectAsStateWithLifecycle()
    SchoolOSNavigationDraftGuard(false, state.busy)
    val feedback = remember { SnackbarHostState() }
    LaunchedEffect(state.message) { state.message?.let { feedback.showSnackbar(it) } }
    var search by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("All") }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var assignRole by remember { mutableStateOf(false) }
    var confirmDeactivation by remember { mutableStateOf(false) }
    var confirmRevoke by remember { mutableStateOf<StaffUserRoleAssignmentDto?>(null) }

    val selected = state.people.firstOrNull { it.id == selectedId }
    fun goBack() {
        when {
            confirmRevoke != null -> confirmRevoke = null
            confirmDeactivation -> confirmDeactivation = false
            assignRole -> assignRole = false
            creating -> creating = false
            editing -> editing = false
            selectedId != null -> selectedId = null
            else -> onBack()
        }
    }
    BackHandler { goBack() }
    LaunchedEffect(selectedId, state.branchId, state.canReadRoles) {
        if (selectedId != null && state.canReadRoles) vm.loadAssignments(selectedId!!)
    }
    LaunchedEffect(state.branchId) {
        selectedId = null
        creating = false
        editing = false
        assignRole = false
        confirmDeactivation = false
        confirmRevoke = null
    }
    LaunchedEffect(state.createdStaffId) {
        if (state.createdStaffId != null) {
            creating = false
            selectedId = state.createdStaffId
        }
    }
    LaunchedEffect(state.message) {
        if (state.message == "Staff profile updated") editing = false
        if (state.message == "Role assigned successfully") assignRole = false
    }

    val roleToRevoke = confirmRevoke
    if (roleToRevoke != null && selected != null) {
        AlertDialog(
            onDismissRequest = { if (!state.busy) confirmRevoke = null },
            title = { Text("Remove ${roleToRevoke.roleName}?") },
            text = { Text("This will remove the ${roleToRevoke.scopeName} role assignment from ${selected.displayName}. Confirm only if their access should change.") },
            confirmButton = {
                SchoolOSTextButton(onClick = {
                        val staffId = selected.id
                        val assignmentId = roleToRevoke.id
                        confirmRevoke = null
                        if (staffId != null && assignmentId != null) vm.revokeRole(staffId, assignmentId)
                    }, enabled = !state.busy && vm.canRevoke(roleToRevoke)) { Text("Remove role") }
            },
            dismissButton = { SchoolOSTextButton(onClick = { confirmRevoke = null }) { Text("Cancel") } }
        )
    }

    if (confirmDeactivation && selected != null) {
        AlertDialog(
            onDismissRequest = { confirmDeactivation = false },
            title = { Text("Deactivate staff account?") },
            text = { Text("${selected.displayName} will lose access. This action is not reversible from the Staff screen.") },
            confirmButton = {
                SchoolOSTextButton(onClick = {
                    confirmDeactivation = false
                    selected.id?.let(vm::deactivate)
                }, enabled = !state.busy) { Text("Deactivate") }
            },
            dismissButton = { SchoolOSTextButton(onClick = { confirmDeactivation = false }) { Text("Cancel") } }
        )
    }

    if (assignRole && selected != null) {
        AssignStaffRoleDialog(
            staff = selected,
            state = state,
            onDismiss = { assignRole = false },
            onAssign = { roleId, scopeType -> selected.id?.let { vm.assignRole(it, roleId, scopeType) } }
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(feedback) },
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            SchoolOSScreenHeader(
                title = when {
                    creating -> "New staff account"
                    editing -> "Edit staff profile"
                    selected != null -> selected.displayName
                    else -> "Staff"
                },
                onBack = ::goBack,
                subtitle = if (state.branchId == null) "Whole school" else "Selected campus",
                actions = {
                    if (!creating && !editing && selected == null && state.canView) {
                        SchoolOSIconAction(onClick = vm::refresh, enabled = !state.loading, description = "Refresh staff", icon = Icons.Filled.Refresh)
                    }
                }
            )
        },
        floatingActionButton = {
            if (state.canCreate && !creating && !editing && selected == null) {
                SchoolOSFab("Add staff", Icons.Filled.Add, { vm.clearFeedback(); creating = true })
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state.error != null) {
                SchoolOSErrorBanner(state.error.orEmpty(), Modifier.padding(horizontal = SchoolOSSpace.screen, vertical = SchoolOSSpace.sm))
            }
            
            when {
                creating -> StaffEditor(
                    person = null,
                    busy = state.busy, error = state.error,
                    onCancel = { creating = false },
                    onCreate = vm::create,
                    onUpdate = { _, _ -> }
                )
                editing && selected != null -> StaffEditor(
                    person = selected,
                    busy = state.busy, error = state.error,
                    onCancel = { editing = false },
                    onCreate = {},
                    onUpdate = vm::update
                )
                selected != null -> StaffDetail(
                    person = selected,
                    state = state,
                    onEdit = { vm.clearFeedback(); editing = true },
                    onAssign = { vm.clearFeedback(); vm.loadRoles(); assignRole = true },
                    onDeactivate = { confirmDeactivation = true },
                    onRetryAssignments = { selected.id?.let { vm.loadAssignments(it, force = true) } },
                    canRevokeAssignment = vm::canRevoke,
                    onRevokeAssignment = { confirmRevoke = it }
                )
                else -> {
                    SchoolOSSearchBar(search, { search = it }, "Search staff by name or email",
                        modifier = Modifier.padding(horizontal = SchoolOSSpace.screen, vertical = SchoolOSSpace.sm))
                    SchoolOSChoiceChips(listOf("All", "Active", "Inactive").map { it to it }, statusFilter, { statusFilter = it },
                        modifier = Modifier.padding(horizontal = SchoolOSSpace.screen))
                    val filtered = remember(state.people, search, statusFilter) {
                        state.people.filter { person ->
                            (person.displayName.contains(search, true) ||
                                person.email?.contains(search, true) == true) &&
                                (statusFilter == "All" ||
                                    (statusFilter == "Active" && person.active != false) ||
                                    (statusFilter == "Inactive" && person.active == false))
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = SchoolOSSpace.screen, end = SchoolOSSpace.screen, top = SchoolOSSpace.md, bottom = SchoolOSSize.floatingActionClearance),
                        verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)
                    ) {
                        item {
                            Text(
                                "${state.people.size} staff loaded" + if (state.hasMore) " · More available" else "",
                                color = slate, fontSize = MaterialTheme.typography.bodySmall.fontSize
                            )
                        }
                        items(filtered, key = { it.id ?: it.email ?: it.displayName }) { person ->
                            SchoolOSPersonRow(person.displayName, subtitle = person.email,
                                status = if (person.active == false) "Inactive" else "Active",
                                statusKind = if (person.active == false) SchoolOSStatus.Error else SchoolOSStatus.Success,
                                onClick = { selectedId = person.id; vm.clearFeedback() })
                        }
                        if (state.loading) {
                            item { Box(Modifier.fillMaxWidth().padding(SchoolOSSpace.md), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(Modifier.size(SchoolOSSize.icon))
                            } }
                        }
                        if (state.hasMore && !state.loading) {
                            item { SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = vm::loadMore, modifier = Modifier) {
                                Text("Load more staff")
                            } } }
                        }
                        if (!state.loading && filtered.isEmpty()) {
                            item { SchoolOSEmptyState("No staff found", "Try a different search or filter.", icon = Icons.Filled.Search) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StaffDetail(
    person: StaffMemberDto,
    state: StaffUiState,
    onEdit: () -> Unit,
    onAssign: () -> Unit,
    onDeactivate: () -> Unit,
    onRetryAssignments: () -> Unit,
    canRevokeAssignment: (StaffUserRoleAssignmentDto) -> Boolean,
    onRevokeAssignment: (StaffUserRoleAssignmentDto) -> Unit
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(SchoolOSSpace.lg),
        verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)
    ) {
        SchoolOSProfileHeader(person.displayName, subtitle = person.email,
            tags = listOf(if (person.active == false) "Inactive" else "Active") +
                (person.roles?.filterNot { it.matches(Regex("[a-fA-F0-9-]{36}")) }.orEmpty()))
        SchoolOSInfoCard("Contact & identity", listOf(
            "Email" to person.email, "Phone" to person.phone, "Other names" to person.otherNames))
        if (state.canReadRoles) {
            SchoolOSPlainCard {
                Column(
                    Modifier.fillMaxWidth().padding(SchoolOSSpace.lg),
                    verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)
                ) {
                    Text("Assigned roles & scope", fontWeight = FontWeight.Bold, color = navy)
                    when {
                        state.assignmentsForStaffId != person.id || state.assignmentsLoading -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(SchoolOSSpace.lg), strokeWidth = SchoolOSSize.progressStroke)
                                Spacer(Modifier.width(SchoolOSSpace.sm))
                                Text("Loading assignments…", color = slate, fontSize = MaterialTheme.typography.labelLarge.fontSize)
                            }
                        }
                        state.assignmentsError != null -> {
                            Text(state.assignmentsError, color = LocalSchoolOSStatus.current.onError, fontSize = MaterialTheme.typography.labelLarge.fontSize)
                            SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = onRetryAssignments) { Text("Try again") } }
                        }
                        state.assignmentsLoaded && state.assignments.isEmpty() -> {
                            Text("No assigned roles returned.", color = slate, fontSize = MaterialTheme.typography.labelLarge.fontSize)
                        }
                        state.assignmentsLoaded -> {
                            state.assignments.forEach { assigned ->
                                Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs)) {
                                    HorizontalDivider()
                                    Text(assigned.roleName, fontWeight = FontWeight.SemiBold, color = navy)
                                    Text(assigned.scopeName, color = slate, fontSize = MaterialTheme.typography.bodySmall.fontSize)
                                    if (!assigned.resources.isNullOrEmpty()) {
                                        Text(
                                            "Restricted resources: " + assigned.resources.joinToString(", ") {
                                                it.name?.takeIf { name -> name.isNotBlank() } ?: it.resourceType ?: "Resource"
                                            }, color = slate, fontSize = MaterialTheme.typography.bodySmall.fontSize
                                        )
                                    }
                                    if (canRevokeAssignment(assigned)) {
                                        SchoolOSIconAction(onClick = { onRevokeAssignment(assigned) }, enabled = !state.busy, description = "Remove assignment", icon = Icons.Filled.PersonRemove)
                                    }
                                }
                            }
                            SchoolOSIconAction(onClick = onRetryAssignments, enabled = !state.busy, description = "Refresh roles", icon = Icons.Filled.Refresh)
                        }
                    }
                }
            }
        }
        SchoolOSCenteredAction {
            if (state.canAssignRole && person.active != false) SchoolOSButton("Assign role", onAssign, enabled = !state.busy, icon = Icons.Filled.PersonAdd)
            if (state.canEdit && person.active != false) SchoolOSOutlinedButton(onClick = onEdit, enabled = !state.busy) {
                SchoolOSButtonIcon(Icons.Filled.Edit, null); Spacer(Modifier.width(SchoolOSSpace.sm)); Text("Edit profile")
            }
            if (state.canDeactivate && person.active != false) SchoolOSOutlinedButton(onClick = onDeactivate, enabled = !state.busy) {
                SchoolOSButtonIcon(Icons.Filled.PersonOff, null); Spacer(Modifier.width(SchoolOSSpace.sm)); Text("Deactivate account")
            }
        }
        Text("Permissions and campus restrictions are enforced by the server.", color = slate, fontSize = MaterialTheme.typography.bodySmall.fontSize)
    }
}

@Composable
private fun StaffInfo(label: String, value: String) {
    SchoolOSKeyValueRow(label, value)
}

@Composable
private fun StaffEditor(
    person: StaffMemberDto?,
    busy: Boolean,
    error: String?,
    onCancel: () -> Unit,
    onCreate: (StaffCreateRequest) -> Unit,
    onUpdate: (String, StaffUpdateRequest) -> Unit
) {
    var firstName by rememberSaveable(person?.id) { mutableStateOf(person?.firstName.orEmpty()) }
    var lastName by rememberSaveable(person?.id) { mutableStateOf(person?.lastName.orEmpty()) }
    var otherNames by rememberSaveable(person?.id) { mutableStateOf(person?.otherNames.orEmpty()) }
    var phone by rememberSaveable(person?.id) { mutableStateOf(person?.phone.orEmpty()) }
    var email by rememberSaveable(person?.id) { mutableStateOf(person?.email.orEmpty()) }
    var password by remember(person?.id) { mutableStateOf("") }
    val formApi = koinInject<FormApi>()
    var customForm by remember(person?.id) { mutableStateOf<FormDetailDto?>(null) }
    var customAnswers by remember(person?.id) { mutableStateOf<Map<String, JsonElement>>(emptyMap()) }
    LaunchedEffect(person?.id) {
        if (person == null) customForm = runCatching { formApi.userRegistrationForm() }.getOrNull()
    }
    val customFields = remember(customForm) {
        customForm?.fields?.let { activeFields(it) }.orEmpty()
    }
    val valid = firstName.isNotBlank() && lastName.isNotBlank() &&
        (person != null || (email.contains('@') && password.length >= 8))

    val changed = firstName != person?.firstName.orEmpty() || lastName != person?.lastName.orEmpty() ||
        otherNames != person?.otherNames.orEmpty() || phone != person?.phone.orEmpty() ||
        email != person?.email.orEmpty() || password.isNotEmpty()
    SchoolOSFormContainer(title = if (person == null) "Add staff" else "Edit staff profile",
        onDismissRequest = onCancel, onSave = {
                if (person == null) {
                    onCreate(StaffCreateRequest(email.trim(), firstName.trim(), lastName.trim(),
                        otherNames.trim().ifBlank { null }, phone.trim().ifBlank { null }, password,
                        customAnswers.takeIf { it.isNotEmpty() }))
                } else {
                    person.id?.let { onUpdate(it, StaffUpdateRequest(firstName.trim(), lastName.trim(),
                        otherNames.trim().ifBlank { null }, phone.trim().ifBlank { null })) }
                }
            }, valid = valid, changed = changed,
        busy = busy, error = error, saveLabel = if (person == null) "Create account" else "Save changes") {
        
        SchoolOSFormSection("Account") {
            if (person == null) {
                SchoolOSTextField(email, { email = it }, "Email address *", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth(),
                    supportingText = "This is the staff member's sign-in name.")
            } else StaffInfo("Email (read-only)", email)
        }
        SchoolOSFormSection("Personal details") {
            SchoolOSTextField(firstName, { firstName = it }, "First name *", modifier = Modifier.fillMaxWidth())
            SchoolOSTextField(lastName, { lastName = it }, "Last name *", modifier = Modifier.fillMaxWidth())
            SchoolOSTextField(otherNames, { otherNames = it }, "Other names", modifier = Modifier.fillMaxWidth())
            SchoolOSTextField(phone, { phone = it }, "Phone", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
        }
        if (person == null) SchoolOSFormSection("Security", description = "Share initial credentials securely. Passwords are not displayed again.") {
            SchoolOSTextField(password, { password = it }, "Initial password *", visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
                supportingText = "At least 8 characters.")
        }
        if (person == null && customFields.isNotEmpty()) SchoolOSFormSection("Additional information", description = "School-configured staff onboarding fields.") {
            DynamicFieldsSection(
                fields = customFields,
                answers = customAnswers,
                errors = emptyMap(),
                enabled = !busy,
                onText = { k, v -> customAnswers = customAnswers + (k to JsonPrimitive(v)) },
                onBoolean = { k, v -> customAnswers = customAnswers + (k to JsonPrimitive(v)) },
                onMulti = { k, opt ->
                    val cur = (customAnswers[k] as? JsonArray)?.map { (it as? JsonPrimitive)?.content.orEmpty() }.orEmpty()
                    val next = if (opt in cur) cur - opt else cur + opt
                    customAnswers = if (next.isEmpty()) customAnswers - k else customAnswers + (k to JsonArray(next.map { JsonPrimitive(it) }))
                },
                onClear = { k -> customAnswers = customAnswers - k }
            )
        }
    }
}

@Composable
private fun AssignStaffRoleDialog(
    staff: StaffMemberDto,
    state: StaffUiState,
    onDismiss: () -> Unit,
    onAssign: (String, String) -> Unit
) {
    var selectedRoleId by rememberSaveable(staff.id) { mutableStateOf("") }
    var scopeType by rememberSaveable(staff.id, state.branchId) {
        mutableStateOf(if (state.branchId == null) "ORGANIZATION" else "BRANCH")
    }
    var roleMenu by remember { mutableStateOf(false) }
    var scopeMenu by remember { mutableStateOf(false) }
    val chosenRole = state.roleChoices.firstOrNull { it.id == selectedRoleId }
    val scopeAvailable = scopeType == "BRANCH" && state.branchId != null ||
        scopeType == "ORGANIZATION" && state.canAssignOrganizationRole
    val duplicate = state.assignmentsForStaffId == staff.id && state.assignmentsLoaded &&
        state.assignments.any { existing ->
            existing.role?.id == selectedRoleId && existing.scopeType == scopeType &&
                (scopeType != "BRANCH" || existing.branchId == state.branchId) &&
                existing.resources.isNullOrEmpty()
        }
    SchoolOSFormContainer(
        title = "Assign role to ${staff.displayName}", onDismissRequest = { if (!state.busy) onDismiss() },
        onSave = { onAssign(selectedRoleId, scopeType) }, valid = selectedRoleId.isNotBlank() && scopeAvailable && !duplicate && !state.busy,
        changed = selectedRoleId.isNotEmpty(), busy = state.busy, error = state.error, saveLabel = "Save"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
                if (!state.canReadRoles) {
                    Text("ROLE_VIEW permission is needed to select a role.", color = LocalSchoolOSStatus.current.onError)
                } else if (!state.rolesLoaded) {
                    Text("Loading available roles…", color = slate)
                } else if (state.roleChoices.isEmpty()) {
                    Text("No assignable roles found.", color = slate)
                }
                SchoolOSDropdownField("Role", chosenRole?.name ?: "Choose role",
                    state.roleChoices.mapNotNull { role -> role.id?.let { it to role.name.orEmpty() } },
                    { selectedRoleId = it }, enabled = state.rolesLoaded && state.roleChoices.isNotEmpty() && !state.busy)

                SchoolOSChoiceField("Scope", buildList {
                        if (state.branchId != null) add("BRANCH" to "Selected campus")
                        if (state.canAssignOrganizationRole) add("ORGANIZATION" to "Whole school")
                    }, scopeType, { scopeType = it }, enabled = !state.busy)

                Text("This role applies across the selected scope, without additional class or subject restrictions.",
                    color = slate, fontSize = MaterialTheme.typography.bodySmall.fontSize)
                if (!scopeAvailable) Text("You cannot assign a role in this scope.",
                    color = LocalSchoolOSStatus.current.onError, fontSize = MaterialTheme.typography.bodySmall.fontSize)
                if (duplicate) Text("This role is already assigned in the chosen scope.",
                    color = LocalSchoolOSStatus.current.onError, fontSize = MaterialTheme.typography.bodySmall.fontSize)
            }
    }
}
