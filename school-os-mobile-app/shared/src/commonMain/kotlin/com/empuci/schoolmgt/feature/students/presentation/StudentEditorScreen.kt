@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.empuci.schoolmgt.feature.students.presentation

import androidx.compose.runtime.saveable.rememberSaveable
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.empuci.schoolmgt.feature.students.data.model.StudentDto
import com.empuci.schoolmgt.feature.students.data.model.StudentCreateRequest
import com.empuci.schoolmgt.feature.students.data.model.StudentUpdateRequest
import com.empuci.schoolmgt.feature.forms.data.FormApi
import com.empuci.schoolmgt.feature.forms.data.FormDetailDto
import com.empuci.schoolmgt.feature.forms.data.activeFields
import com.empuci.schoolmgt.feature.forms.presentation.DynamicFieldsSection
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import org.koin.compose.koinInject

private val ink: Color @Composable get() = MaterialTheme.colorScheme.onSurface
private val muted: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant

@Composable
private fun SelectionField(
    label: String,
    value: String,
    options: List<Pair<String, String>>,
    enabled: Boolean,
    onSelect: (String) -> Unit
) {
    SchoolOSDropdownField(label, value.ifBlank { "Choose $label" }, options, onSelect,
        enabled = enabled && options.isNotEmpty())
}

private fun validDate(s: String): Boolean {
    if (!Regex("\\d{4}-\\d{2}-\\d{2}").matches(s)) return false
    val parts = s.split("-")
    val month = parts[1].toIntOrNull() ?: return false
    val day = parts[2].toIntOrNull() ?: return false
    return month in 1..12 && day in 1..31
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentEditorScreen(
    student: StudentDto?,
    state: StudentsUiState,
    onBack: () -> Unit,
    onEnroll: (StudentCreateRequest) -> Unit,
    onUpdate: (String, StudentUpdateRequest) -> Unit,
    onLoadChoices: () -> Unit,
    onChooseSession: (String) -> Unit,
    onClearError: () -> Unit
) {
    val schoolProfile=com.empuci.schoolmgt.core.ui.theme.LocalSchoolProfile.current
    val settingsError=com.empuci.schoolmgt.core.ui.theme.LocalSchoolSettingsError.current
    val retrySettings=com.empuci.schoolmgt.core.ui.theme.LocalReloadSchoolSettings.current
    val automaticAdmission=schoolProfile?.automaticAdmission==true
    val admissionReady=schoolProfile!=null
    val isCreate = student == null
    var first by rememberSaveable(student?.id) { mutableStateOf(student?.firstName.orEmpty()) }
    var last by rememberSaveable(student?.id) { mutableStateOf(student?.lastName.orEmpty()) }
    var other by rememberSaveable(student?.id) { mutableStateOf(student?.otherNames.orEmpty()) }
    var gender by rememberSaveable(student?.id) { mutableStateOf(student?.gender ?: "MALE") }
    var admissionNumber by rememberSaveable { mutableStateOf("") }
    var dob by rememberSaveable { mutableStateOf("") }
    var admitted by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable(student?.id) { mutableStateOf(student?.enrollmentStatus ?: "ACTIVE") }
    var suspendedDays by rememberSaveable(student?.id) { mutableStateOf("") }
    var sectionId by rememberSaveable { mutableStateOf<String?>(null) }
    var termId by rememberSaveable { mutableStateOf<String?>(null) }
    var showConfirm by remember { mutableStateOf(false) }
    var localError by rememberSaveable { mutableStateOf<String?>(null) }
    val formApi = koinInject<FormApi>()
    var customForm by remember(student?.id) { mutableStateOf<FormDetailDto?>(null) }
    var customAnswers by remember(student?.id) { mutableStateOf<Map<String, JsonElement>>(emptyMap()) }
    LaunchedEffect(student?.id) {
        customForm = runCatching { formApi.studentOnboardingForm() }.getOrNull()
    }
    val customFields = remember(customForm) { customForm?.fields?.let(::activeFields).orEmpty() }
    val customPayload: Map<String, JsonElement>? = customAnswers.takeIf { it.isNotEmpty() }

    LaunchedEffect(isCreate) { if (isCreate) onLoadChoices() }
    LaunchedEffect(state.selectedSessionId) { sectionId = null; termId = null }

    fun submit() {
        localError = null
        if (first.isBlank() || last.isBlank()) {
            localError = "First and last names are required."
            return
        }
        if (isCreate) {
            if (!admissionReady || (!automaticAdmission&&admissionNumber.isBlank()) || !validDate(dob) || !validDate(admitted)) {
                localError = "Check admission settings, admission number and dates."
                return
            }
            if (sectionId == null || termId == null) {
                localError = "Select an academic session, class section and term."
                return
            }
        } else if (status == "SUSPENDED" && (suspendedDays.toIntOrNull() ?: 0) <= 0) {
            localError = "Enter a positive number of suspension days."
            return
        }
        showConfirm = true
    }
    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text(if (isCreate) "Enroll student?" else "Save student changes?") },
            text = { Text(if (isCreate) "A new student record will be added to this campus." else "This updates the student's official profile and enrollment status.") },
            confirmButton = {
                SchoolOSTextButton(onClick = {
                    showConfirm = false
                    onClearError()
                    if (isCreate) onEnroll(StudentCreateRequest(
                        admissionNumber = if(automaticAdmission)null else admissionNumber.trim(),
                        firstName = first.trim(), lastName = last.trim(),
                        otherNames = other.trim().ifBlank { null },
                        dateOfBirth = dob.trim(), gender = gender,
                        classSectionId = sectionId!!, admissionDate = admitted.trim(), termId = termId!!,
                        customFields = customPayload
                    )) else if (student?.id != null) onUpdate(student.id, StudentUpdateRequest(
                        firstName = first.trim(), lastName = last.trim(),
                        otherNames = other.trim().ifBlank { null }, gender = gender,
                        enrollmentStatus = status,
                        suspendedDays = if (status == "SUSPENDED") suspendedDays.toInt() else null,
                        customFields = customPayload
                    ))
                }) { Text("Confirm") }
            },
            dismissButton = { SchoolOSTextButton(onClick = { showConfirm = false }) { Text("Cancel") } }
        )
    }

    val changed = first != student?.firstName.orEmpty() || last != student?.lastName.orEmpty() ||
        other != student?.otherNames.orEmpty() || gender != (student?.gender ?: "MALE") ||
        status != (student?.enrollmentStatus ?: "ACTIVE") || suspendedDays.isNotEmpty() ||
        admissionNumber.isNotEmpty() || dob.isNotEmpty() || admitted.isNotEmpty() || sectionId != null || termId != null
    SchoolOSNavigationDraftGuard(changed)
    val valid = first.isNotBlank() && last.isNotBlank() &&
        (if (isCreate) admissionReady && (automaticAdmission || admissionNumber.isNotBlank()) && validDate(dob) && validDate(admitted) && sectionId != null && termId != null
        else status != "SUSPENDED" || (suspendedDays.toIntOrNull() ?: 0) > 0)
    if (!isCreate) {
        SchoolOSFormContainer("Edit student", onBack, ::submit,
            valid = valid && !state.choicesLoading && state.canEditStudent, changed = changed,
            busy = state.writeBusy, error = localError ?: state.writeError) {
            SchoolOSFormSection("Personal details", description = "How the student appears on records and reports.") {
                SchoolOSTextField(first, { first = it }, "First name *", enabled = !state.writeBusy, modifier = Modifier.fillMaxWidth())
                SchoolOSTextField(last, { last = it }, "Last name *", enabled = !state.writeBusy, modifier = Modifier.fillMaxWidth())
                SchoolOSTextField(other, { other = it }, "Other names", enabled = !state.writeBusy, modifier = Modifier.fillMaxWidth())
                SchoolOSChoiceField("Gender", listOf("MALE" to "Male", "FEMALE" to "Female", "OTHER" to "Other"),
                    gender, { gender = it }, enabled = !state.writeBusy)
            }
            SchoolOSFormSection("Enrollment", description = "Admission number, date of birth, admission date and class are managed by the school server.") {
                SchoolOSChoiceField("Enrollment status", listOf("ACTIVE", "GRADUATED", "WITHDRAWN", "SUSPENDED", "EXPELLED")
                    .map { it to it.lowercase().replaceFirstChar { c -> c.uppercase() } },
                    status, { status = it }, enabled = !state.writeBusy)
                if (status == "SUSPENDED") {
                    SchoolOSTextField(suspendedDays, { suspendedDays = it }, "Suspension days *", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
                        supportingText = "How many days the suspension lasts.")
                }
            }
            if (customFields.isNotEmpty()) {
                SchoolOSFormSection("Additional information", description = "School-configured student onboarding fields.") {
                    DynamicFieldsSection(
                        fields = customFields,
                        answers = customAnswers,
                        errors = emptyMap(),
                        enabled = !state.writeBusy,
                        onText = { k, v -> customAnswers = customAnswers + (k to JsonPrimitive(v)) },
                        onBoolean = { k, v -> customAnswers = customAnswers + (k to JsonPrimitive(v)) },
                        onMulti = { k, opt ->
                            val cur = (customAnswers[k] as? JsonArray)?.map { (it as? JsonPrimitive)?.content.orEmpty() }.orEmpty()
                            val next = if (opt in cur) cur - opt else cur + opt
                            customAnswers = if (next.isEmpty()) customAnswers - k else customAnswers + (k to JsonArray(next.map(::JsonPrimitive)))
                        },
                        onClear = { k -> customAnswers = customAnswers - k }
                    )
                }
            }
        }
        return
    }
    var discard by remember { mutableStateOf(false) }
    fun requestBack() { if (!state.writeBusy) { if (changed) discard = true else onBack() } }
    androidx.compose.ui.backhandler.BackHandler { requestBack() }
    if (discard) AlertDialog(onDismissRequest = { discard = false }, title = { Text("Discard changes?") },
        text = { Text("Your unsaved student details will be lost.") },
        confirmButton = { SchoolOSTextButton(onClick = { discard = false; onBack() }) { Text("Discard") } },
        dismissButton = { SchoolOSTextButton(onClick = { discard = false }) { Text("Keep editing") } })
    Scaffold(containerColor = MaterialTheme.colorScheme.background,
        topBar = { SchoolOSScreenHeader("Enroll student", onBack = { requestBack() }, subtitle = "Add a new student to this campus") },
        bottomBar = { SchoolOSStickyActionBar("Enroll student", ::submit,
            enabled = valid && changed && !state.choicesLoading && state.canEnroll, busy = state.writeBusy,
            onCancel = ::requestBack) }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(SchoolOSSpace.screen),
            verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.xl)) {
            (localError ?: state.writeError)?.let { SchoolOSErrorBanner(it) }
            SchoolOSFormSection("Personal details", description = "Names as they appear on official records.") {
            SchoolOSTextField(first, { first = it }, "First name *", enabled = !state.writeBusy, modifier = Modifier.fillMaxWidth())
            SchoolOSTextField(last, { last = it }, "Last name *", enabled = !state.writeBusy, modifier = Modifier.fillMaxWidth())
            SchoolOSTextField(other, { other = it }, "Other names", enabled = !state.writeBusy, modifier = Modifier.fillMaxWidth())
            SchoolOSChoiceField("Gender", listOf("MALE" to "Male", "FEMALE" to "Female", "OTHER" to "Other"),
                gender, { gender = it }, enabled = !state.writeBusy)
            }
            SchoolOSFormSection("Admission record", description = "Admission number and key dates.") {

                if(!admissionReady){
                    Text(settingsError?:"Loading admission-number settings…")
                    SchoolOSTextButton(onClick=retrySettings,enabled=!state.writeBusy){Text("Reload school settings")}
                }else if(automaticAdmission) Text("Admission number: assigned automatically by the school server.")
                else SchoolOSTextField(admissionNumber, { admissionNumber = it }, "Admission number *", enabled = !state.writeBusy, modifier = Modifier.fillMaxWidth())
                SchoolOSDateField(dob, { dob = it }, "Date of birth *", enabled = !state.writeBusy, modifier = Modifier.fillMaxWidth())
                SchoolOSDateField(admitted, { admitted = it }, "Admission date *", enabled = !state.writeBusy, modifier = Modifier.fillMaxWidth())
            }
            SchoolOSFormSection("Placement", description = "Where the student starts: session, class and term.") {
                if (state.choicesLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                state.choicesError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                    SchoolOSCenteredAction { SchoolOSOutlinedButton(onClick = onLoadChoices) { Text("Retry loading choices") } }
                }
                SelectionField("Academic session",
                    state.sessions.firstOrNull { it.id == state.selectedSessionId }?.name.orEmpty(),
                    state.sessions.mapNotNull { s -> s.id?.let { it to (s.name ?: "Academic session") } },
                    !state.writeBusy && !state.choicesLoading,
                    onSelect = onChooseSession)
                val sections = state.sections.filter {
                    it.academicSessionId == state.selectedSessionId
                }
                SelectionField("Class section",
                    sections.firstOrNull { it.id == sectionId }?.title.orEmpty(),
                    sections.mapNotNull { s -> s.id?.let { it to s.title } },
                    !state.writeBusy && !state.choicesLoading, onSelect = { sectionId = it })
                if (sections.isEmpty() && !state.choicesLoading && state.choicesError == null) {
                    Text("No class sections are configured for this session in the selected campus.",
                        color = muted, fontSize = MaterialTheme.typography.bodySmall.fontSize)
                }
                SelectionField("Term", state.terms.firstOrNull { it.id == termId }?.name.orEmpty(),
                    state.terms.filter { it.status != "ARCHIVED" }.mapNotNull { term ->
                        term.id?.let { it to (term.name ?: "Term") }
                    }, !state.writeBusy && !state.choicesLoading,
                    onSelect = { termId = it })
            }
            if (customFields.isNotEmpty()) {
                SchoolOSFormSection("Additional information", description = "School-configured student onboarding fields.") {
                    DynamicFieldsSection(
                        fields = customFields,
                        answers = customAnswers,
                        errors = emptyMap(),
                        enabled = !state.writeBusy,
                        onText = { k, v -> customAnswers = customAnswers + (k to JsonPrimitive(v)) },
                        onBoolean = { k, v -> customAnswers = customAnswers + (k to JsonPrimitive(v)) },
                        onMulti = { k, opt ->
                            val cur = (customAnswers[k] as? JsonArray)?.map { (it as? JsonPrimitive)?.content.orEmpty() }.orEmpty()
                            val next = if (opt in cur) cur - opt else cur + opt
                            customAnswers = if (next.isEmpty()) customAnswers - k else customAnswers + (k to JsonArray(next.map(::JsonPrimitive)))
                        },
                        onClear = { k -> customAnswers = customAnswers - k }
                    )
                }
            }
        }
    }
}
