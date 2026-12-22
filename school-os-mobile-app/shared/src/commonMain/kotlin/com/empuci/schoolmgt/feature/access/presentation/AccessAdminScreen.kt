package com.empuci.schoolmgt.feature.access.presentation

import androidx.compose.runtime.saveable.rememberSaveable
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.unit.dp
import androidx.compose.ui.backhandler.BackHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import com.empuci.schoolmgt.core.security.PermissionEvaluator
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.security.SessionState
import com.empuci.schoolmgt.feature.access.data.model.*
import com.empuci.schoolmgt.feature.forms.data.activeFields
import com.empuci.schoolmgt.feature.forms.presentation.DynamicFieldsSection
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

private val Navy: Color @Composable get() = MaterialTheme.colorScheme.onSurface
private val Canvas: Color @Composable get() = MaterialTheme.colorScheme.background
private val Accent: Color @Composable get() = MaterialTheme.colorScheme.primary
private val Muted: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
private val Radius = SchoolOSShape.card

private fun UserResponseDto.displayName(): String = "$firstName $lastName".trim().ifBlank { email }
private fun String.friendlyType() = replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }

/** Names are displayed to users; UUIDs stay inside DTOs, never in text fields. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun AccessAdminRoute(onBack: () -> Unit, initialTab: Int = 0) {
    val sessionManager = koinInject<SessionManager>()
    val vm = koinViewModel<AccessAdminViewModel>()
    val sessionState by sessionManager.state.collectAsStateWithLifecycle()
    val branchId by sessionManager.activeBranchId.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()
    SchoolOSNavigationDraftGuard(false, state.busy)
    val feedback = remember { SnackbarHostState() }
    LaunchedEffect(state.message) { state.message?.let { feedback.showSnackbar(it) } }
    val session = (sessionState as? SessionState.SignedIn)?.session
    if (session == null) {
        BackHandler { onBack() }
        Text("Sign in to manage accounts.", modifier = Modifier.padding(SchoolOSSpace.xl))
        return
    }

    val codes = remember(session, branchId) {
        PermissionEvaluator.visiblePermissionCodes(session, branchId)
    }
    val canReadUsers = "USER_VIEW" in codes
    val canCreateUser = "USER_CREATE" in codes
    val canEditUser = "USER_UPDATE" in codes
    // In Whole school context, allow editing only with an explicit organization-scoped grant.
    // An active-campus permission must never be treated as organization-wide authorization.
    val canEditOrganizationUser = session.user.assignments.any {
        it.scope.type == "ORGANIZATION" && "USER_UPDATE" in it.permissions
    }
    val canDisableUser = "USER_DISABLE" in codes
    val canEnableUser = "USER_ENABLE" in codes
    val canResetUserPassword = "USER_RESET_PASSWORD" in codes
    val canReadRoles = "ROLE_VIEW" in codes
    val canReadPermissions = "PERMISSION_VIEW" in codes
    val canAssign = "ROLE_ASSIGN" in codes && canReadRoles
    val canRevoke = "ROLE_REVOKE" in codes
    val canEditRole = "ROLE_UPDATE" in codes && canReadRoles && canReadPermissions
    // Built-in roles belong to the entire school: require an organization-scoped grant.
    val canEditSystemRole = session.user.assignments.any {
        it.scope.type == "ORGANIZATION" && "ROLE_UPDATE" in it.permissions
    } && canReadRoles && canReadPermissions
    val canCreateRole = "ROLE_CREATE" in codes && canReadRoles && canReadPermissions
    val canDeleteRole = "ROLE_DELETE" in codes && canReadRoles
    val canAssignOrganization = session.user.assignments.any {
        it.scope.type == "ORGANIZATION" && "ROLE_ASSIGN" in it.permissions
    } && canReadRoles
    val canRevokeOrganization = session.user.assignments.any {
        it.scope.type == "ORGANIZATION" && "ROLE_REVOKE" in it.permissions
    }
    val branches = remember(session) { PermissionEvaluator.explicitBranches(session) }
    val contextName = if (branchId == null) "Whole school" else
        branches.firstOrNull { it.first == branchId }?.second ?: "Selected campus"
    val scope = if (branchId == null) SchoolRequestScope.ORGANIZATION else SchoolRequestScope.ACTIVE_BRANCH

    var tab by rememberSaveable(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 3)) }
    var selectedUser by remember { mutableStateOf<UserResponseDto?>(null) }
    var detailTab by remember { mutableIntStateOf(0) } // 0 profile, 1 access

    fun back() {
        when {
            selectedUser != null && detailTab == 1 -> detailTab = 0
            selectedUser != null -> { vm.clearSensitiveResult(); selectedUser = null; tab = 0 }
            tab != 0 -> tab = 0
            else -> onBack()
        }
    }
    BackHandler(enabled = true) { back() }

    LaunchedEffect(session.user.id, branchId) {
        selectedUser = null
        detailTab = 0
        tab = initialTab.coerceIn(0, 3)
        vm.loadInitial(canReadRoles, canReadPermissions, canReadUsers, scope)
    }
    LaunchedEffect(selectedUser?.id, detailTab, branchId) {
        vm.clearSensitiveResult()
        if (detailTab == 1) selectedUser?.id?.let { vm.loadUserAssignments(it, scope) }
        else selectedUser?.id?.let { vm.loadUserProfile(it, scope) }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(feedback) },
        containerColor = Canvas,
        topBar = {
            SchoolOSScreenHeader(if (selectedUser != null) (if (detailTab == 0) "User profile" else "Manage access") else if (tab == 3) "Roles & permissions" else "Users",
                onBack = { back() }, subtitle = if (selectedUser == null) "People, roles and permissions" else null)
        },
        bottomBar = {
            if (selectedUser == null) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    val tabs = listOf(
                        Triple("Users", Icons.Filled.Groups, 0),
                        Triple("Create", Icons.Filled.PersonAdd, 1),
                        Triple("Assign", Icons.Filled.Shield, 2),
                        Triple("Roles", Icons.Filled.Key, 3)
                    )
                    tabs.forEach { (label, icon, index) ->
                        NavigationBarItem(
                            selected = tab == index,
                            onClick = { tab = index },
                            icon = { Icon(icon, contentDescription = null) },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (selectedUser == null) {
                Surface(color = MaterialTheme.colorScheme.surface) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = SchoolOSSpace.lg, vertical = SchoolOSSpace.sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(shape = CircleShape, color = Accent.copy(alpha = 0.10f)) {
                            Icon(Icons.Filled.Shield, null, Modifier.padding(SchoolOSSpace.sm), tint = Accent)
                        }
                        Spacer(Modifier.width(SchoolOSSpace.sm))
                        Column {
                            Text(contextName, fontWeight = FontWeight.SemiBold, color = Navy)
                            Text("Permissions and access depend on this context", style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                    }
                }
            }
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            state.error?.let { StatusMessage(it, isError = true) }

            val user = selectedUser?.let { chosen ->
                state.updatedUser?.takeIf { it.id == chosen.id }
                    ?: state.users.firstOrNull { it.id == chosen.id }
                    ?: chosen
            }
            if (user != null) {
                Column(Modifier.fillMaxSize()) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = SchoolOSSpace.lg, vertical = SchoolOSSpace.sm),
                        horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)
                    ) {
                        FilterChip(
                            selected = detailTab == 0,
                            onClick = { detailTab = 0 },
                            label = { Text("Profile") }
                        )
                        FilterChip(
                            selected = detailTab == 1,
                            onClick = { detailTab = 1 },
                            label = { Text("Roles & access") }
                        )
                    }
                    if (detailTab == 0) {
                        UserProfileDetails(
                            vm = vm, state = state, user = user, scope = scope,
                            signedInUserId = session.user.id,
                            canEdit = if (scope == SchoolRequestScope.ORGANIZATION)
                                canEditOrganizationUser else canEditUser,
                            canDisable = canDisableUser,
                            canEnable = canEnableUser, canReset = canResetUserPassword
                        )
                    } else {
                        AssignmentDetails(
                            vm = vm, state = state, user = user, branchId = branchId,
                            branchName = contextName,
                            canAssign = canAssign,
                            canRevoke = canRevoke,
                            canAssignOrganization = canAssignOrganization,
                            canRevokeOrganization = canRevokeOrganization
                        )
                    }
                }
            } else {
                when (tab) {
                    0 -> UserDirectory(vm, state, scope, canReadUsers) {
                        selectedUser = it
                        detailTab = 0
                    }
                    1 -> CreateAccount(vm, state, canCreateUser, scope) {
                        selectedUser = it
                        detailTab = 1
                    }
                    2 -> UserDirectory(vm, state, scope, canReadUsers,
                        heading = "Choose a person", subtitle = "Select someone to review or change their access") {
                        selectedUser = it
                        detailTab = 1
                    }
                    else -> RoleEditor(vm, state, canEditRole, canEditSystemRole, canCreateRole, canDeleteRole, canReadRoles)
                }
            }
        }
    }
}

@Composable
private fun StatusMessage(message: String, isError: Boolean) {
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = SchoolOSSpace.lg, vertical = SchoolOSSpace.xs),
        shape = SchoolOSShape.card,
        color = if (isError) MaterialTheme.colorScheme.errorContainer else LocalSchoolOSStatus.current.success
    ) {
        Text(
            message,
            modifier = Modifier.padding(SchoolOSSpace.md),
            color = if (isError) MaterialTheme.colorScheme.onErrorContainer else LocalSchoolOSStatus.current.onSuccess,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun UserDirectory(
    vm: AccessAdminViewModel,
    state: AccessAdminState,
    scope: SchoolRequestScope,
    allowed: Boolean,
    heading: String = "People",
    subtitle: String = "Find a person, then manage their roles and permissions",
    onChoose: (UserResponseDto) -> Unit
) {
    if (!allowed) { PermissionMissing("USER_VIEW"); return }
    var query by remember(scope) { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(horizontal = SchoolOSSpace.lg, vertical = SchoolOSSpace.md)) {
        Text(heading, style = MaterialTheme.typography.headlineSmall, color = Navy, fontWeight = FontWeight.Bold)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Muted)
        Spacer(Modifier.height(SchoolOSSpace.md))
        SchoolOSTextField(query, { query = it }, "Search by name or email", leading = { Icon(Icons.Filled.Search, null) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        if (scope == SchoolRequestScope.ORGANIZATION) {
            SchoolOSActionGroup() {
                SchoolOSOutlinedButton(onClick = { vm.loadUsers(query, scope) }, enabled = !state.busy) { Text("Search all users") }
                SchoolOSOutlinedButton(onClick = { query = ""; vm.loadUsers("", scope) }, enabled = !state.busy) { Text("Clear") }
            }
        } else {
            Text("Searching loaded campus users. Use Load more for additional accounts.",
                color = Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = SchoolOSSpace.xs))
        }
        Spacer(Modifier.height(SchoolOSSpace.sm))
        Text("${state.usersTotal} accounts", style = MaterialTheme.typography.titleSmall, color = Navy)
        Spacer(Modifier.height(SchoolOSSpace.sm))
        val visible = state.users.filter {
            val q = query.trim()
            q.isEmpty() || it.displayName().contains(q, ignoreCase = true) || it.email.contains(q, ignoreCase = true)
        }
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
            items(visible, key = { it.id }) { user ->
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth().clickable { onChoose(user) },
                    shape = Radius,
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.elevatedCardElevation(defaultElevation = SchoolOSSize.hairline)
                ) {
                    Row(Modifier.fillMaxWidth().padding(SchoolOSSpace.md), verticalAlignment = Alignment.CenterVertically) {
                        Surface(color = Accent.copy(alpha = .10f), shape = CircleShape) {
                            Icon(Icons.Filled.Person, null, Modifier.padding(SchoolOSSpace.md), tint = Accent)
                        }
                        Spacer(Modifier.width(SchoolOSSpace.md))
                        Column(Modifier.weight(1f)) {
                            Text(user.displayName(), color = Navy, fontWeight = FontWeight.SemiBold)
                            Text(user.email, style = MaterialTheme.typography.bodySmall, color = Muted)
                            Text(if (user.isActive == false) "Inactive" else "Active",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (user.isActive == false) MaterialTheme.colorScheme.error else LocalSchoolOSStatus.current.onSuccess)
                        }
                        Icon(Icons.Filled.ArrowForward, contentDescription = "Select ${user.displayName()}", tint = Accent)
                    }
                }
            }
            if (!state.usersLastPage) {
                item {
                    SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = { vm.loadUsers(state.usersSearch, scope, nextPage = true) }, enabled = !state.busy, modifier = Modifier) { Text("Load more people") } }
                }
            }
            if (visible.isEmpty() && !state.busy) {
                item { Text("No matching accounts. Try another name or search.", modifier = Modifier.padding(SchoolOSSpace.md), color = Muted) }
            }
        }
    }
}

@Composable
private fun CreateAccount(
    vm: AccessAdminViewModel,
    state: AccessAdminState,
    allowed: Boolean,
    scope: SchoolRequestScope,
    onAssign: (UserResponseDto) -> Unit
) {
    if (!allowed) { PermissionMissing("USER_CREATE"); return }
    var first by rememberSaveable { mutableStateOf("") }
    var last by rememberSaveable { mutableStateOf("") }
    var other by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    var formOpen by rememberSaveable { mutableStateOf(true) }
    var submitted by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(submitted, state.createdUser, state.busy) {
        if (submitted && !state.busy && state.createdUser != null && state.error == null) {
            formOpen = false; submitted = false
        }
    }
    Column(Modifier.fillMaxSize().padding(SchoolOSSpace.screen), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
        Text("School users", style = MaterialTheme.typography.titleMedium)
        SchoolOSCenteredAction { SchoolOSButton("Add a school user", { vm.clearCustomUserValues(); first = ""; last = ""; other = ""; email = ""; phone = ""; password = ""; formOpen = true }, enabled = !state.busy) }
        state.createdUser?.let { created ->
            ElevatedCard(colors = CardDefaults.elevatedCardColors(containerColor = LocalSchoolOSStatus.current.success)) {
                Column(Modifier.padding(SchoolOSSpace.lg), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                    Text("${created.displayName()} was created", fontWeight = FontWeight.SemiBold)
                    Text("Next, choose the role and scope for this account.", style = MaterialTheme.typography.bodySmall)
                    SchoolOSCenteredAction { SchoolOSButton(onClick = { onAssign(created) }) { Text("Set up access"); Spacer(Modifier.width(SchoolOSSpace.sm)); SchoolOSButtonIcon(Icons.Filled.ArrowForward, null) } }
                }
            }
        }
    }
    if (formOpen) SchoolOSFormContainer("Add a school user", { formOpen = false; submitted = false; first = ""; last = ""; other = ""; email = ""; phone = ""; password = "" }, { confirm = true },
        valid = !state.busy && first.isNotBlank() && last.isNotBlank() && email.contains('@') && password.length >= 8,
        changed = first.isNotEmpty() || last.isNotEmpty() || other.isNotEmpty() || email.isNotEmpty() || phone.isNotEmpty() || password.isNotEmpty(),
        busy = state.busy, error = state.error, saveLabel = "Review account") {
        Text("Create the account first. You'll choose their access next.", style = MaterialTheme.typography.bodySmall)
                SchoolOSTextField(first, { first = it }, "First name", modifier = Modifier.fillMaxWidth())
                SchoolOSTextField(last, { last = it }, "Last name", modifier = Modifier.fillMaxWidth())
                SchoolOSTextField(other, { other = it }, "Other names (optional)", modifier = Modifier.fillMaxWidth())
                SchoolOSTextField(email, { email = it }, "Email address", modifier = Modifier.fillMaxWidth())
                SchoolOSTextField(phone, { phone = it }, "Phone (optional)", modifier = Modifier.fillMaxWidth())
                state.customUserForm?.let { form ->
                    HorizontalDivider()
                    Text("Additional information", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    DynamicFieldsSection(
                        fields = activeFields(form.fields), answers = state.customUserValues, errors = emptyMap(),
                        enabled = !state.busy,
                        onText = { key, value -> vm.setCustomUserValue(key, JsonPrimitive(value)) },
                        onBoolean = { key, value -> vm.setCustomUserValue(key, JsonPrimitive(value)) },
                        onMulti = { key, option ->
                            val current = (state.customUserValues[key] as? JsonArray)?.map { (it as? JsonPrimitive)?.content.orEmpty() }.orEmpty()
                            val next = if (option in current) current - option else current + option
                            vm.setCustomUserValue(key, JsonArray(next.map { JsonPrimitive(it) }))
                        },
                        onClear = vm::clearCustomUserValue,
                    )
                }
                HorizontalDivider()
                Text("Account security", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                SchoolOSTextField(password, { password = it }, "Initial password (8+ characters)", visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())

        Text("Share initial credentials securely.", style = MaterialTheme.typography.bodySmall)
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Create this account?") },
            text = { Text("Create $first $last ($email)? No permissions are assigned automatically.") },
            confirmButton = { SchoolOSTextButton(onClick = {
                confirm = false
                submitted = true
                vm.createUser(UserCreateRequest(email.trim(), password, first.trim(), last.trim(),
                    other.trim().ifBlank { null }, phone.trim().ifBlank { null }, null), scope)
                password = ""
            }) { Text("Create") } },
            dismissButton = { SchoolOSTextButton(onClick = { confirm = false }) { Text("Cancel") } }
        )
    }
}


/** Phase 3.5B: profile and account controls, separate from role assignment. */
@Composable
private fun UserProfileDetails(
    vm: AccessAdminViewModel,
    state: AccessAdminState,
    user: UserResponseDto,
    scope: SchoolRequestScope,
    signedInUserId: String,
    canEdit: Boolean,
    canDisable: Boolean,
    canEnable: Boolean,
    canReset: Boolean
) {
    var editing by remember(user.id) { mutableStateOf(false) }
    var first by rememberSaveable(user.id) { mutableStateOf(user.firstName) }
    var last by rememberSaveable(user.id) { mutableStateOf(user.lastName) }
    var other by rememberSaveable(user.id) { mutableStateOf(user.otherNames.orEmpty()) }
    var email by rememberSaveable(user.id) { mutableStateOf(user.email) }
    var phone by rememberSaveable(user.id) { mutableStateOf(user.phone.orEmpty()) }
    var confirmStatus by remember(user.id) { mutableStateOf<Boolean?>(null) }
    var confirmReset by remember(user.id) { mutableStateOf(false) }
    val canChangeProfile = canEdit
    val self = user.id == signedInUserId
    LaunchedEffect(state.updatedUser) {
        if (state.updatedUser?.id == user.id && editing) editing = false
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(SchoolOSSpace.lg),
        verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)
    ) {
        Surface(shape = Radius, color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().padding(SchoolOSSpace.lg), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                Text(user.displayName(), color = Navy, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(user.email, color = Muted)
                Text(if (user.isActive == false) "Inactive account" else "Active account",
                    color = if (user.isActive == false) MaterialTheme.colorScheme.error else LocalSchoolOSStatus.current.onSuccess,
                    fontWeight = FontWeight.SemiBold)
                HorizontalDivider()
                if (editing && canChangeProfile) {
                    SchoolOSFormContainer("Edit user profile", { editing = false }, {
                                vm.editUserProfile(user.id, UserUpdateRequest(
                                    firstName = first.trim(), lastName = last.trim(),
                                    otherNames = other.trim().ifBlank { null },
                                    phone = phone.trim().ifBlank { null }, email = email.trim()
                                ), scope)
                            },
                        valid = !state.busy && first.isNotBlank() && last.isNotBlank() && email.contains('@'),
                        changed = first != user.firstName || last != user.lastName || other != user.otherNames.orEmpty() ||
                            email != user.email || phone != user.phone.orEmpty(), busy = state.busy, error = state.error) {

                    SchoolOSTextField(first, { first = it }, "First name", modifier = Modifier.fillMaxWidth())
                    SchoolOSTextField(last, { last = it }, "Last name", modifier = Modifier.fillMaxWidth())
                    SchoolOSTextField(other, { other = it }, "Other names", modifier = Modifier.fillMaxWidth())
                    SchoolOSTextField(email, { email = it }, "Email", modifier = Modifier.fillMaxWidth())
                    SchoolOSTextField(phone, { phone = it }, "Phone", modifier = Modifier.fillMaxWidth())
                    state.customUserForm?.let { form ->
                        HorizontalDivider()
                        Text("Additional information", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        DynamicFieldsSection(
                            fields = activeFields(form.fields), answers = state.customUserValues, errors = emptyMap(),
                            enabled = !state.busy,
                            onText = { key, value -> vm.setCustomUserValue(key, JsonPrimitive(value)) },
                            onBoolean = { key, value -> vm.setCustomUserValue(key, JsonPrimitive(value)) },
                            onMulti = { key, option ->
                                val current = (state.customUserValues[key] as? JsonArray)?.map { (it as? JsonPrimitive)?.content.orEmpty() }.orEmpty()
                                val next = if (option in current) current - option else current + option
                                vm.setCustomUserValue(key, JsonArray(next.map { JsonPrimitive(it) }))
                            },
                            onClear = vm::clearCustomUserValue,
                        )
                    }

                    }
                } else {
                    user.otherNames?.takeIf { it.isNotBlank() }?.let { Text("Other names: $it") }
                    Text("Phone: ${user.phone?.takeIf { it.isNotBlank() } ?: "Not provided"}", color = Muted)
                    state.customUserForm?.let { form ->
                        val values = user.customFields.orEmpty()
                        val shown = activeFields(form.fields).mapNotNull { field -> values[field.key]?.let { field.displayLabel to customAnswerText(it) } }
                        if (shown.isNotEmpty()) {
                            HorizontalDivider()
                            Text("Additional information", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            shown.forEach { (label, value) -> Text("$label: $value", color = Muted, style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                    if (canChangeProfile) {
                        Text(
                            if (scope == SchoolRequestScope.ORGANIZATION)
                                "Editing across this school · Organization permission"
                            else "Editing in the selected campus",
                            color = Muted, style = MaterialTheme.typography.bodySmall
                        )
                        SchoolOSIconAction(onClick = {
                            first = user.firstName; last = user.lastName
                            other = user.otherNames.orEmpty(); phone = user.phone.orEmpty()
                            email = user.email
                            vm.clearCustomUserValues()
                            user.customFields?.forEach { (key, value) -> vm.setCustomUserValue(key, value) }
                            editing = true
                        }, enabled = !state.busy, description = "Edit profile", icon = Icons.Filled.Edit)
                    } else if (scope == SchoolRequestScope.ORGANIZATION) {
                        Text("Organization-scoped USER_UPDATE access is required to edit here. " +
                            "Select an authorized campus for branch-level editing.",
                            color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        if (canEnable || canDisable || canReset) {
            Surface(shape = Radius, color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.fillMaxWidth().padding(SchoolOSSpace.lg), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                    Text("Account security", color = Navy, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (user.isActive == false && canEnable) {
                        SchoolOSIconAction(onClick = { confirmStatus = true }, enabled = !state.busy, description = "Enable account", icon = Icons.Filled.PersonAdd)
                    } else if (user.isActive != false && canDisable && !self) {
                        SchoolOSIconAction(onClick = { confirmStatus = false }, enabled = !state.busy, description = "Disable account", icon = Icons.Filled.PersonOff)
                    }
                    if (self && canDisable) Text("You cannot disable your own signed-in account here.",
                        color = Muted, style = MaterialTheme.typography.bodySmall)
                    if (canReset && !self) {
                        SchoolOSIconAction(onClick = { confirmReset = true }, enabled = !state.busy, description = "Reset password", icon = Icons.Filled.LockReset)
                    }
                    if (canEdit && !self) {
                        Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                            SchoolOSOutlinedButton(
                                onClick = { vm.archiveUser(user.id, scope) },
                                enabled = !state.busy
                            ) { Text("Archive") }
                            SchoolOSOutlinedButton(
                                onClick = { vm.restoreUser(user.id, scope) },
                                enabled = !state.busy
                            ) { Text("Restore") }
                        }
                    }
                }
            }
        }
        state.oneTimePassword?.takeIf { state.passwordResetUserId == user.id }?.let { oneTime ->
            Surface(shape = Radius, color = LocalSchoolOSStatus.current.warning) {
                Column(Modifier.fillMaxWidth().padding(SchoolOSSpace.lg), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                    Text("Temporary password (shown once)", fontWeight = FontWeight.Bold)
                    Text(oneTime, fontWeight = FontWeight.SemiBold)
                    Text("Share privately with the user. It will be hidden when you leave this profile.",
                        style = MaterialTheme.typography.bodySmall)
                    SchoolOSIconAction(onClick = { vm.clearSensitiveResult() }, description = "Hide password", icon = Icons.Filled.VisibilityOff)
                }
            }
        }
    }
    confirmStatus?.let { enable ->
        AlertDialog(
            onDismissRequest = { confirmStatus = null },
            title = { Text(if (enable) "Enable this account?" else "Disable this account?") },
            text = { Text(if (enable) "${user.displayName()} will be able to sign in again." else
                "${user.displayName()} will lose access. Existing sessions may remain active until the server revokes them.") },
            confirmButton = { SchoolOSTextButton(onClick = {
                confirmStatus = null
                vm.setUserEnabled(user.id, enable, scope)
            }) { Text(if (enable) "Enable" else "Disable") } },
            dismissButton = { SchoolOSTextButton(onClick = { confirmStatus = null }) { Text("Cancel") } }
        )
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset password?") },
            text = { Text("Generate a new temporary password for ${user.displayName()}? Only continue if the account owner has requested it.") },
            confirmButton = { SchoolOSTextButton(onClick = {
                confirmReset = false
                vm.resetUserPassword(user.id, scope)
            }) { Text("Reset password") } },
            dismissButton = { SchoolOSTextButton(onClick = { confirmReset = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun AssignmentDetails(
    vm: AccessAdminViewModel,
    state: AccessAdminState,
    user: UserResponseDto,
    branchId: String?,
    branchName: String,
    canAssign: Boolean,
    canRevoke: Boolean,
    canAssignOrganization: Boolean,
    canRevokeOrganization: Boolean
) {
    if (!canAssign && !canRevoke) { PermissionMissing("ROLE_ASSIGN or ROLE_REVOKE"); return }
    val scope = if (branchId == null) SchoolRequestScope.ORGANIZATION else SchoolRequestScope.ACTIVE_BRANCH
    var role by remember(user.id) { mutableStateOf<RoleDto?>(null) }
    var roleDropdown by remember { mutableStateOf(false) }
    var scopeType by rememberSaveable(user.id, branchId) { mutableStateOf(if (canAssignOrganization) "ORGANIZATION" else "BRANCH") }
    var confirmGrant by remember { mutableStateOf(false) }
    var pendingRemoval by remember { mutableStateOf<UserRoleAssignmentDto?>(null) }
    var unrestrictedAcknowledged by remember(user.id) { mutableStateOf(false) }
    var showPicker by remember(user.id) { mutableStateOf(false) }
    var resourceType by remember(user.id) { mutableStateOf("CLASS_SECTION") }
    var searchResource by remember(user.id) { mutableStateOf("") }
    val addedResources = remember(user.id) { mutableStateListOf<Pair<ResourceScopeRequest, String>>() }
    val grantScope = if (scopeType == "ORGANIZATION") SchoolRequestScope.ORGANIZATION else SchoolRequestScope.ACTIVE_BRANCH
    LaunchedEffect(resourceType, grantScope, showPicker) {
        if (showPicker) vm.loadResourceChoices(resourceType, "", grantScope)
    }
    LaunchedEffect(branchId) {
        addedResources.clear()
        unrestrictedAcknowledged = false
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(SchoolOSSpace.lg),
        verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)
    ) {
        Surface(color = MaterialTheme.colorScheme.primary, shape = Radius) {
            Row(Modifier.fillMaxWidth().padding(SchoolOSSpace.lg), verticalAlignment = Alignment.CenterVertically) {
                Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.15f), shape = CircleShape) {
                    Icon(Icons.Filled.Person, null, Modifier.padding(SchoolOSSpace.md), tint = MaterialTheme.colorScheme.onPrimary)
                }
                Spacer(Modifier.width(SchoolOSSpace.md))
                Column {
                    Text(user.displayName(), color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(user.email, color = MaterialTheme.colorScheme.onPrimary.copy(alpha = .78f), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Text("Current access", color = Navy, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (state.loadedUserId != user.id && state.busy) {
            CircularProgressIndicator()
        } else if (state.loadedUserId == user.id && state.assignments.isEmpty()) {
            Text("No role assignments found for this context.", color = Muted)
        }
        if (state.loadedUserId == user.id) state.assignments.forEach { grant ->
            ElevatedCard(shape = Radius, colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(SchoolOSSpace.md), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs)) {
                    Text(grant.role?.name ?: "Role", style = MaterialTheme.typography.titleMedium, color = Navy)
                    Text(if (grant.scopeType == "ORGANIZATION") "Whole school" else grant.branchName ?: "Campus assignment",
                        color = Muted, style = MaterialTheme.typography.bodySmall)
                    grant.resources.orEmpty().forEach { r ->
                        Text("${r.resourceType?.friendlyType() ?: "Resource"}: ${r.name ?: "Restricted resource"}",
                            style = MaterialTheme.typography.bodySmall)
                    }
                    if (canRevoke && grant.id != null && (grant.scopeType != "ORGANIZATION" || canRevokeOrganization) &&
                        (grant.scopeType == "ORGANIZATION" || branchId == null || grant.branchId == branchId)) {
                        SchoolOSIconAction(onClick = { pendingRemoval = grant }, description = "Remove assignment", icon = Icons.Filled.PersonRemove)
                    }
                }
            }
        }
        SchoolOSIconAction(onClick = { vm.loadUserAssignments(user.id, scope) }, enabled = !state.busy, description = "Refresh assignments", icon = Icons.Filled.Refresh)
        SchoolOSCenteredAction { SchoolOSTextButton({ vm.loadEffectiveAssignments(user.id, scope) }, enabled = !state.busy) { Text("Show effective access") } }
        if (state.effectiveUserId == user.id) state.effectiveAssignments?.let { effective ->
            SchoolOSCollapsibleSection("Effective access", "${effective.size} assignments", initiallyExpanded = true) {
                if (effective.isEmpty()) Text("No effective assignments in this context.")
                effective.forEach { grant -> Text("${grant.role?.name ?: "Role"} · ${grant.scopeType ?: "School"}") }
            }
        }
        if (canAssign) {
            Spacer(Modifier.height(SchoolOSSpace.sm))
            Text("Grant new access", color = Navy, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Surface(shape = Radius, color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.fillMaxWidth().padding(SchoolOSSpace.lg), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
                    Text("1. Choose a role", fontWeight = FontWeight.SemiBold)
                    Box {
                        SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = { roleDropdown = true }, modifier = Modifier) {
                            Text(role?.name ?: "Select role by name")
                        } }
                        DropdownMenu(expanded = roleDropdown, onDismissRequest = { roleDropdown = false }) {
                            state.roles.filter { it.id != null }.forEach { item ->
                                DropdownMenuItem(text = { Text(item.name ?: "Unnamed role") }, onClick = {
                                    role = item; roleDropdown = false
                                })
                            }
                        }
                    }
                    Text("2. Choose where it applies", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                        FilterChip(selected = scopeType == "ORGANIZATION", onClick = {
                            scopeType = "ORGANIZATION"; addedResources.clear(); unrestrictedAcknowledged = false
                        }, enabled = canAssignOrganization, label = { Text("Whole school") })
                        FilterChip(selected = scopeType == "BRANCH", onClick = {
                            scopeType = "BRANCH"; addedResources.clear(); unrestrictedAcknowledged = false
                        }, enabled = branchId != null, label = { Text("This campus") })
                    }
                    if (scopeType == "BRANCH") Text("Campus: $branchName", color = Muted, style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider()
                    Text("3. Restrict access to resources (optional)", fontWeight = FontWeight.SemiBold)
                    Text("Choose classes, sections, subjects or students by name. If none are chosen, this grant may have broad access.",
                        style = MaterialTheme.typography.bodySmall, color = Muted)
                    SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = { showPicker = !showPicker }, modifier = Modifier) {
                        SchoolOSButtonIcon(Icons.Filled.Add, null); Spacer(Modifier.width(SchoolOSSpace.sm)); Text(if (showPicker) "Close resource picker" else "Choose restricted resources")
                    } }
                    if (showPicker) {
                        val supported = listOf("CLASS_SECTION", "CLASS", "SUBJECT", "STUDENT")
                        Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs)) {
                            supported.chunked(2).forEach { pair ->
                                Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs)) {
                                    pair.forEach { type ->
                                        FilterChip(
                                            selected = resourceType == type,
                                            onClick = { resourceType = type; searchResource = "" },
                                            label = { Text(type.friendlyType(), maxLines = 1) }
                                        )
                                    }
                                }
                            }
                        }
                        SchoolOSTextField(searchResource, { searchResource = it }, "Find ${resourceType.friendlyType().lowercase()} by name", modifier = Modifier.fillMaxWidth())
                        if (resourceType == "STUDENT") {
                            SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = { vm.loadResourceChoices(resourceType, searchResource, grantScope) }) { Text("Search students") } }
                        }
                        state.resourceError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                        val options = if (state.resourceChoicesType == resourceType && state.resourceChoicesScope == grantScope)
                            state.resourceChoices.filter { it.label.contains(searchResource.trim(), ignoreCase = true) }.take(20)
                        else emptyList()
                        if (options.isEmpty() && !state.busy) Text("No available names for this resource type.", style = MaterialTheme.typography.bodySmall)
                        options.forEach { choice ->
                            val included = addedResources.any { it.first.resourceType == resourceType && it.first.resourceId == choice.id }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = included, enabled = !state.busy, onCheckedChange = { checked ->
                                    if (checked && !included) addedResources.add(ResourceScopeRequest(resourceType, choice.id) to choice.label)
                                    if (!checked) addedResources.removeAll { it.first.resourceId == choice.id && it.first.resourceType == resourceType }
                                    unrestrictedAcknowledged = false
                                })
                                Text(choice.label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                    if (addedResources.isNotEmpty()) {
                        Text("Restricted to:", fontWeight = FontWeight.SemiBold)
                        addedResources.forEach { selected ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("${selected.first.resourceType.friendlyType()}: ${selected.second}", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                                SchoolOSIconAction(onClick = { addedResources.remove(selected); unrestrictedAcknowledged = false }, description = "Remove", icon = Icons.Filled.Close)
                            }
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = unrestrictedAcknowledged, onCheckedChange = { unrestrictedAcknowledged = it })
                            Text("I understand this assignment may grant broad access without resource restrictions.",
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    SchoolOSCenteredAction { SchoolOSButton(onClick = { confirmGrant = true }, enabled = !state.busy && role?.id != null &&
                            ((scopeType == "ORGANIZATION" && canAssignOrganization) || (scopeType == "BRANCH" && branchId != null)) &&
                            (addedResources.isNotEmpty() || unrestrictedAcknowledged), modifier = Modifier) { Text("Review assignment") } }
                }
            }
        }
    }
    if (confirmGrant) {
        AlertDialog(onDismissRequest = { confirmGrant = false },
            title = { Text("Confirm access grant") },
            text = { Text("Give ${user.displayName()} the ${role?.name ?: "selected"} role in " +
                (if (scopeType == "ORGANIZATION") "the whole school" else branchName) +
                "? Resource restrictions: ${if (addedResources.isEmpty()) "none (potentially broad access)" else addedResources.joinToString { it.second }}.") },
            confirmButton = { SchoolOSTextButton(onClick = {
                confirmGrant = false
                val roleId = role?.id ?: return@SchoolOSTextButton
                vm.assignRole(user.id, RoleAssignRequest(roleId = roleId, scopeType = scopeType,
                    branchId = if (scopeType == "BRANCH") branchId else null,
                    resourceScopes = addedResources.map { it.first }), grantScope)
                unrestrictedAcknowledged = false
            }) { Text("Assign") } },
            dismissButton = { SchoolOSTextButton(onClick = { confirmGrant = false }) { Text("Cancel") } }
        )
    }
    pendingRemoval?.let { pending ->
        AlertDialog(onDismissRequest = { pendingRemoval = null },
            title = { Text("Remove this assignment?") },
            text = { Text("Remove ${pending.role?.name ?: "role"} from ${user.displayName()}? This may immediately remove their access.") },
            confirmButton = { SchoolOSTextButton(onClick = {
                pendingRemoval = null
                val id = pending.id ?: return@SchoolOSTextButton
                vm.revokeRole(user.id, id, if (pending.scopeType == "ORGANIZATION")
                    SchoolRequestScope.ORGANIZATION else scope)
            }) { Text("Remove") } },
            dismissButton = { SchoolOSTextButton(onClick = { pendingRemoval = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun RoleEditor(
    vm: AccessAdminViewModel,
    state: AccessAdminState,
    canEdit: Boolean,
    canEditSystemRole: Boolean,
    canCreate: Boolean,
    canDelete: Boolean,
    canView: Boolean
) {
    if (!canView) { PermissionMissing("ROLE_VIEW"); return }
    var createMode by remember { mutableStateOf(false) }
    var selectedRoleId by rememberSaveable { mutableStateOf<String?>(null) }
    var roleMenu by remember { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedCodes by remember { mutableStateOf(setOf<String>()) }
    var filter by remember { mutableStateOf("") }
    var confirmSave by remember { mutableStateOf(false) }
    var confirmArchive by remember { mutableStateOf(false) }

    // Always reference the latest server data after save/archive.
    val selected = state.roles.firstOrNull { it.id == selectedRoleId }
    val canEditSelected = !createMode && canEdit && selected != null && selected.active != false &&
        (selected.systemRole != true || canEditSystemRole) && selected.name != "SCHOOL_OWNER"
    val canDeleteSelected = !createMode && canDelete && selected?.systemRole == false && selected.active != false
    val editable = if (createMode) canCreate else canEditSelected

    val changed = createMode || selected != null && (
                    if (selected.systemRole == true) {
                        selectedCodes != selected.permissionCodes.orEmpty().toSet()
                    } else {
                        name.trim() != selected.name.orEmpty() ||
                        description.trim() != selected.description.orEmpty() ||
                        selectedCodes != selected.permissionCodes.orEmpty().toSet()
                    }
                )
    SchoolOSNavigationDraftGuard(editable && changed && (name.isNotBlank() || description.isNotBlank() || selectedCodes.isNotEmpty()))
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(SchoolOSSpace.screen),
            verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {

        Text("Roles & permissions", color = Navy, style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold)
        Text("Choose a role to view its settings or create a new role.",
            color = Muted, style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
            FilterChip(selected = !createMode, onClick = { createMode = false }, label = { Text("Existing roles") })
            if (canCreate) FilterChip(selected = createMode, onClick = {
                createMode = true
                name = ""
                description = ""
                selectedCodes = emptySet()
            }, label = { Text("New role") })
        }
        if (!createMode) {
            SchoolOSDropdownField("Role", selected?.name ?: "Choose a role by name",
                state.roles.filter { it.id != null }.sortedBy { it.name ?: "" }.mapNotNull { role ->
                    role.id?.let { id -> id to ((role.name ?: "Unnamed role") +
                        (if (role.active == false) " (archived)" else if (role.systemRole == true) " (system)" else "")) }
                }, { id ->
                    state.roles.firstOrNull { it.id == id }?.let { role ->
                        selectedRoleId = role.id; name = role.name.orEmpty()
                        description = role.description.orEmpty()
                        selectedCodes = role.permissionCodes.orEmpty().toSet()
                    }
                }, enabled = !state.busy)

            if (selected != null) {
                Text(when {
                    selected.active == false -> "This role is archived and cannot be edited."
                    selected.name == "SCHOOL_OWNER" -> "School Owner is protected: permissions cannot be edited here."
                    selected.systemRole == true && !canEditSystemRole ->
                        "Built-in role: organization-level ROLE_UPDATE permission is required."
                    !canEdit -> "You can view this role, but do not have permission to edit it."
                    selected.systemRole == true -> "Built-in role: permissions may be changed. Name and description are locked."
                    else -> "Changes affect everyone assigned to this role."
                }, color = Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (createMode || selected != null) {
            if (editable && (createMode || selected?.systemRole != true)) {
                SchoolOSTextField(name, { name = it }, "Role name", modifier = Modifier.fillMaxWidth())
                SchoolOSTextField(description, { description = it }, "Description (optional)", singleLine = false, maxLines = 4, modifier = Modifier.fillMaxWidth())
            } else if (selected != null) {
                Text(selected.name.orEmpty(), color = Navy, fontWeight = FontWeight.SemiBold)
                Text(selected.description?.takeIf { it.isNotBlank() } ?: "No description", color = Muted)
            }
            if (editable) {
                SchoolOSTextField(filter, { filter = it }, "Find a permission", leading = { Icon(Icons.Filled.Search, null) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            Text("${selectedCodes.size} permissions", color = Navy, style = MaterialTheme.typography.labelMedium)
            val displayed = state.permissions.filter {
                val q = filter.trim()
                it.code != null && (q.isEmpty() || it.code.contains(q, true) ||
                    (it.name?.contains(q, true) == true) || (it.module?.contains(q, true) == true))
            }.sortedWith(compareBy({ it.module ?: "" }, { it.name ?: "" }))
            displayed.groupBy { it.module ?: "General" }.forEach { (module, permissions) ->
                key(filter, module) {
                    SchoolOSCollapsibleSection(module,
                        "${permissions.count { it.code in selectedCodes }} of ${permissions.size} selected",
                        initiallyExpanded = filter.isNotBlank()) {
            permissions.forEach { permission ->
                val code = permission.code ?: return@forEach
                if (!editable && code !in selectedCodes) return@forEach
                Surface(color = MaterialTheme.colorScheme.surface, shape = SchoolOSShape.control) {
                    Row(Modifier.fillMaxWidth().clickable(enabled = editable) {
                        selectedCodes = if (code in selectedCodes) selectedCodes - code else selectedCodes + code
                    }.padding(horizontal = SchoolOSSpace.md, vertical = SchoolOSSpace.xs), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(permission.name ?: code, style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium)
                            Text(permission.module ?: "General", color = Muted,
                                style = MaterialTheme.typography.labelSmall)
                        }
                        if (editable) {
                            Checkbox(checked = code in selectedCodes, onCheckedChange = { yes ->
                                selectedCodes = if (yes) selectedCodes + code else selectedCodes - code
                            })
                        } else {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = Accent)
                        }
                    }
                }
            }
                    }
                }
            }

            if (canDeleteSelected) {
                SchoolOSIconAction(onClick = { confirmArchive = true }, enabled = !state.busy, description = "Archive this role", icon = Icons.Filled.Archive)
            }
        }
    
        }
        if (editable) SchoolOSStickyActionBar(if (createMode) "Review new role" else "Review changes",
            { confirmSave = true }, enabled = name.isNotBlank() && changed, busy = state.busy)
    }
    if (confirmSave) {
        val old = if (createMode) emptySet() else selected?.permissionCodes.orEmpty().toSet()
        val added = selectedCodes - old
        val removed = old - selectedCodes
        AlertDialog(
            onDismissRequest = { confirmSave = false },
            title = { Text(if (createMode) "Create role?" else "Save role changes?") },
            text = { Text("${added.size} permissions added, ${removed.size} removed. " +
                if (createMode) "This role will be available for assignment." else
                    "This immediately changes access for everyone assigned to this role. " +
                    "Test with a non-admin account afterward.") },
            confirmButton = { SchoolOSTextButton(onClick = {
                confirmSave = false
                if (createMode) vm.createCustomRole(name, description, selectedCodes)
                else selected?.let { vm.saveRole(it, name, description, selectedCodes) }
            }) { Text("Confirm") } },
            dismissButton = { SchoolOSTextButton(onClick = { confirmSave = false }) { Text("Cancel") } }
        )
    }
    if (confirmArchive && selected != null) {
        AlertDialog(
            onDismissRequest = { confirmArchive = false },
            title = { Text("Archive ${selected.name}?") },
            text = { Text("This role will become inactive. Existing assignments may lose its permissions. " +
                "You cannot undo this from the app.") },
            confirmButton = { SchoolOSTextButton(onClick = {
                confirmArchive = false
                vm.archiveCustomRole(selected)
            }) { Text("Archive") } },
            dismissButton = { SchoolOSTextButton(onClick = { confirmArchive = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun PermissionMissing(code: String) {
    Column(Modifier.fillMaxWidth().padding(SchoolOSSpace.xl), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
        Icon(Icons.Filled.Shield, null, tint = Muted)
        Text("Not available in this context", style = MaterialTheme.typography.titleMedium)
        Text("Required permission: $code", color = Muted, style = MaterialTheme.typography.bodySmall)
    }
}

private fun customAnswerText(value: JsonElement): String = when (value) {
    is JsonPrimitive -> value.content
    is JsonArray -> value.joinToString(", ") { customAnswerText(it) }
    else -> value.toString()
}
