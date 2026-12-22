package com.empuci.schoolmgt.feature.careers.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.network.RecruitmentScope
import com.empuci.schoolmgt.core.platform.ReceiptPicker
import com.empuci.schoolmgt.core.platform.ReceiptPreview
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import com.empuci.schoolmgt.feature.careers.data.*
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun CareersRoute(onBack: () -> Unit, vm: CareersViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    CareersScreen(state = state, onBack = onBack, vm = vm)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CareersScreen(state: CareersState, onBack: () -> Unit, vm: CareersViewModel) {
    var showVacancyForm by remember { mutableStateOf(false) }
    var editingVacancy by remember { mutableStateOf<CareerVacancyDto?>(null) }
    var showEvalTemplateForm by remember { mutableStateOf(false) }
    var showOnboardingTemplateForm by remember { mutableStateOf(false) }
    var showOfferFormForApp by remember { mutableStateOf<String?>(null) }
    var showInterviewFormForApp by remember { mutableStateOf<String?>(null) }
    var showNoteForApp by remember { mutableStateOf<String?>(null) }
    var showReviewForApp by remember { mutableStateOf<String?>(null) }
    var showStatusForApp by remember { mutableStateOf<CareerApplicationDetailDto?>(null) }
    var showCancelInterview by remember { mutableStateOf<CareerInterviewDto?>(null) }
    var showCompleteInterview by remember { mutableStateOf<CareerInterviewDto?>(null) }
    var showWaiveItem by remember { mutableStateOf<Pair<String, CareerOnboardingItemSummary>?>(null) }

    val hasDetail = state.selectedVacancy != null || state.selectedApplication != null ||
        state.selectedInterview != null || state.selectedHandoff != null

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            SchoolOSTopBar(
                title = when {
                    state.selectedVacancy != null -> state.selectedVacancy.title
                    state.selectedApplication != null -> state.selectedApplication.fullName
                    state.selectedInterview != null -> "Interview"
                    state.selectedHandoff != null -> state.selectedHandoff.handoff.roleTitle
                    else -> "Recruitment & Onboarding"
                },
                leading = {
                    SchoolOSIconAction(
                        onClick = {
                            when {
                                state.selectedVacancy != null -> vm.closeVacancyDetail()
                                state.selectedApplication != null -> vm.closeApplicationDetail()
                                state.selectedInterview != null -> vm.closeInterviewDetail()
                                state.selectedHandoff != null -> vm.closeHandoff()
                                else -> onBack()
                            }
                        },
                        enabled = !state.busy,
                        description = "Back",
                        icon = Icons.AutoMirrored.Filled.ArrowBack
                    )
                },
                actions = {
                    if (!hasDetail && state.tab == CareersTab.VACANCIES && state.can("CAREER_VACANCY_MANAGE")) {
                        SchoolOSIconAction(
                            onClick = { editingVacancy = null; showVacancyForm = true },
                            enabled = !state.busy,
                            description = "New vacancy",
                            icon = Icons.Default.Add
                        )
                    }
                    SchoolOSIconAction(
                        onClick = vm::refreshTab,
                        enabled = !state.loading && !state.busy,
                        description = "Refresh",
                        icon = Icons.Default.Refresh
                    )
                }
            )
        }
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (state.loading || state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())

            if (!hasDetail) {
                if (state.canAllCampuses && state.tab != CareersTab.ONBOARDING) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = SchoolOSSpace.screen, vertical = SchoolOSSpace.xs),
                        horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)
                    ) {
                        FilterChip(
                            selected = state.scope == RecruitmentScope.CURRENT_BRANCH,
                            onClick = { vm.setScope(RecruitmentScope.CURRENT_BRANCH) },
                            label = { Text("Current branch") }
                        )
                        FilterChip(
                            selected = state.scope == RecruitmentScope.ALL_CAMPUSES,
                            onClick = { vm.setScope(RecruitmentScope.ALL_CAMPUSES) },
                            label = { Text("All campuses") }
                        )
                    }
                }
                ScrollableTabRow(
                    selectedTabIndex = CareersTab.entries.indexOf(state.tab),
                    containerColor = MaterialTheme.colorScheme.background,
                    edgePadding = SchoolOSSpace.screen
                ) {
                    CareersTab.entries.forEach { t ->
                        Tab(
                            selected = state.tab == t,
                            onClick = { vm.selectTab(t) },
                            text = { Text(t.label) }
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize().widthIn(max = SchoolOSSize.contentMax).align(Alignment.CenterHorizontally),
                contentPadding = PaddingValues(SchoolOSSpace.screen),
                verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)
            ) {
                state.notice?.let { item { AssistChip(onClick = vm::clearNotice, label = { Text(it) }) } }
                state.error?.let { item { SchoolOSErrorBanner(it) } }

                when {
                    state.selectedVacancy != null -> item {
                        VacancyDetailCard(
                            v = state.selectedVacancy,
                            state = state,
                            onEdit = { editingVacancy = state.selectedVacancy; showVacancyForm = true },
                            vm = vm
                        )
                    }
                    state.selectedApplication != null -> {
                        val app = state.selectedApplication
                        item {
                            ApplicationDetailCard(
                                app = app,
                                state = state,
                                onChangeStatus = { showStatusForApp = app },
                                onAddNote = { showNoteForApp = app.id },
                                onAddReview = { showReviewForApp = app.id },
                                onScheduleInterview = { showInterviewFormForApp = app.id },
                                onCreateOffer = { showOfferFormForApp = app.id },
                                vm = vm
                            )
                        }
                    }
                    state.selectedInterview != null -> item {
                        InterviewDetailCard(
                            iv = state.selectedInterview,
                            state = state,
                            onCancel = { showCancelInterview = state.selectedInterview },
                            onComplete = { showCompleteInterview = state.selectedInterview },
                            vm = vm
                        )
                    }
                    state.selectedHandoff != null -> item {
                        OnboardingDetailCard(
                            detail = state.selectedHandoff,
                            evidence = state.evidence,
                            state = state,
                            onWaive = { item -> showWaiveItem = state.selectedHandoff.handoff.id to item },
                            vm = vm
                        )
                    }
                    state.tab == CareersTab.VACANCIES -> {
                        if (!state.can("CAREER_VACANCY_VIEW")) {
                            item { Text("You do not have permission to view vacancies.", style = MaterialTheme.typography.bodySmall) }
                        } else {
                            item {
                                var q by remember(state.vacancySearch) { mutableStateOf(state.vacancySearch) }
                                OutlinedTextField(
                                    q, { q = it }, label = { Text("Search vacancies") }, singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    trailingIcon = {
                                        IconButton(onClick = { vm.searchVacancies(q, state.vacancyStatus) }) {
                                            Icon(Icons.Default.Search, "Search")
                                        }
                                    }
                                )
                            }
                            if (state.vacancies.isEmpty() && !state.loading) {
                                item { SchoolOSEmptyState("No vacancies", "Create a vacancy to start hiring.") }
                            }
                            items(state.vacancies, key = { it.id }) { v ->
                                SchoolOSListRow(
                                    v.title,
                                    listOfNotNull(v.department, v.employmentType, v.branchName ?: v.location).joinToString(" · "),
                                    icon = Icons.Default.Work,
                                    trailing = { SchoolOSStatusPill(v.status.replace('_', ' ')) },
                                    onClick = { vm.openVacancy(v.id) }
                                )
                            }
                            if (state.vacancyHasMore) {
                                item { SchoolOSOutlinedButton(onClick = vm::loadMoreVacancies, enabled = !state.loading) { Text("Load more") } }
                            }
                        }
                    }
                    state.tab == CareersTab.APPLICATIONS || state.tab == CareersTab.OFFERS -> {
                        if (!state.can("CAREER_APPLICATION_VIEW")) {
                            item { Text("You do not have permission to view applications.", style = MaterialTheme.typography.bodySmall) }
                        } else {
                            if (state.tab == CareersTab.OFFERS) {
                                item { Text("Select an application to view, create, send, or revoke offers.", style = MaterialTheme.typography.bodySmall) }
                            }
                            item {
                                var q by remember(state.applicationSearch) { mutableStateOf(state.applicationSearch) }
                                OutlinedTextField(
                                    q, { q = it }, label = { Text("Search applications") }, singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    trailingIcon = {
                                        IconButton(onClick = { vm.searchApplications(q, state.applicationStatus) }) {
                                            Icon(Icons.Default.Search, "Search")
                                        }
                                    }
                                )
                            }
                            if (state.applications.isEmpty() && !state.loading) {
                                item { SchoolOSEmptyState("No applications", "Candidate applications will appear here.") }
                            }
                            items(state.applications, key = { it.id }) { a ->
                                SchoolOSListRow(
                                    a.candidateName ?: a.candidateEmail ?: "Candidate",
                                    listOfNotNull(a.vacancyTitle, a.candidateEmail).joinToString(" · "),
                                    icon = Icons.Default.PersonSearch,
                                    trailing = { SchoolOSStatusPill(a.status.replace('_', ' ')) },
                                    onClick = { vm.openApplication(a.id) }
                                )
                            }
                            if (state.tab == CareersTab.APPLICATIONS && state.applicationHasMore) {
                                item { SchoolOSOutlinedButton(onClick = vm::loadMoreApplications, enabled = !state.loading) { Text("Load more") } }
                            }
                        }
                    }
                    state.tab == CareersTab.INTERVIEWS -> {
                        if (state.interviews.isEmpty() && !state.loading) {
                            item { SchoolOSEmptyState("No interviews", "Schedule an interview from an application detail screen.") }
                        }
                        items(state.interviews, key = { it.id }) { iv ->
                            SchoolOSListRow(
                                iv.applicationCandidateName ?: iv.vacancyTitle ?: "Interview",
                                listOfNotNull(iv.vacancyTitle, iv.mode, iv.scheduledStartAt?.take(16)?.replace('T', ' ')).joinToString(" · "),
                                icon = Icons.Default.Event,
                                trailing = { SchoolOSStatusPill(iv.status.replace('_', ' ')) },
                                onClick = { vm.openInterview(iv.id) }
                            )
                        }
                    }
                    state.tab == CareersTab.EVALUATIONS -> {
                        if (state.can("CAREER_EVALUATION_TEMPLATE_MANAGE")) {
                            item {
                                SchoolOSButton("New evaluation template", { showEvalTemplateForm = true }, enabled = !state.busy)
                            }
                        }
                        if (state.evaluationTemplates.isEmpty() && !state.loading) {
                            item { SchoolOSEmptyState("No evaluation templates", "Create scorecard templates to assign to interviews.") }
                        }
                        items(state.evaluationTemplates, key = { it.id }) { t ->
                            SchoolOSListRow(
                                t.name,
                                listOfNotNull(t.description, "${t.versions.size} version(s)").joinToString(" · "),
                                icon = Icons.Default.FactCheck,
                                trailing = { SchoolOSStatusPill(t.status ?: "ACTIVE") }
                            )
                        }
                    }
                    state.tab == CareersTab.ONBOARDING -> {
                        item { SchoolOSSectionHeading("Onboarding handoffs", "Track post-offer checklists and evidence") }
                        if (state.handoffs.isEmpty() && !state.loading) {
                            item { Text("No onboarding handoffs yet.", style = MaterialTheme.typography.bodySmall) }
                        }
                        items(state.handoffs, key = { it.id }) { h ->
                            SchoolOSListRow(
                                h.roleTitle,
                                listOfNotNull(h.candidateName, h.proposedStartDate).joinToString(" · "),
                                icon = Icons.Default.HowToReg,
                                trailing = { SchoolOSStatusPill(h.status.replace('_', ' ')) },
                                onClick = { vm.openHandoff(h.id) }
                            )
                        }
                        item { SchoolOSSectionHeading("Onboarding templates", "Checklist templates for new hires") }
                        if (state.can("CAREER_ONBOARDING_TEMPLATE_MANAGE")) {
                            item { SchoolOSOutlinedButton(onClick = { showOnboardingTemplateForm = true }, enabled = !state.busy) { Text("New template") } }
                        }
                        items(state.onboardingTemplates, key = { "tpl-" + it.id }) { tpl ->
                            SchoolOSListRow(
                                tpl.name,
                                if (tpl.archived) "Archived" else "Active",
                                icon = Icons.Default.Checklist
                            )
                        }
                    }
                }
            }
        }
    }

    if (showVacancyForm) {
        VacancyFormDialog(
            initial = editingVacancy,
            branchId = state.branchId,
            busy = state.busy,
            onDismiss = { showVacancyForm = false },
            onSave = { req -> vm.saveVacancy(editingVacancy?.id, req); showVacancyForm = false }
        )
    }

    if (showEvalTemplateForm) {
        SimpleTwoFieldDialog(
            title = "New evaluation template",
            label1 = "Template name",
            label2 = "Description (optional)",
            onDismiss = { showEvalTemplateForm = false },
            onSave = { name, desc -> vm.createEvaluationTemplate(name, desc); showEvalTemplateForm = false }
        )
    }

    if (showOnboardingTemplateForm) {
        SimpleOneFieldDialog(
            title = "New onboarding template",
            label = "Template name",
            onDismiss = { showOnboardingTemplateForm = false },
            onSave = { name -> vm.createOnboardingTemplate(name); showOnboardingTemplateForm = false }
        )
    }

    showStatusForApp?.let { app ->
        StatusUpdateDialog(
            current = app.status,
            onDismiss = { showStatusForApp = null },
            onSave = { status, note -> vm.changeApplicationStatus(app.id, status, note); showStatusForApp = null }
        )
    }

    showNoteForApp?.let { appId ->
        SimpleOneFieldDialog(
            title = "Add internal note",
            label = "Note",
            onDismiss = { showNoteForApp = null },
            onSave = { note -> vm.addNote(appId, note); showNoteForApp = null }
        )
    }

    showReviewForApp?.let { appId ->
        SimpleTwoFieldDialog(
            title = "Add review",
            label1 = "Recommendation (e.g. HIRE, MAYBE, NO)",
            label2 = "Feedback",
            onDismiss = { showReviewForApp = null },
            onSave = { rec, fb -> vm.addReview(appId, rec, fb); showReviewForApp = null }
        )
    }

    showInterviewFormForApp?.let { appId ->
        ScheduleInterviewDialog(
            onDismiss = { showInterviewFormForApp = null },
            onSave = { req -> vm.scheduleInterview(appId, req); showInterviewFormForApp = null }
        )
    }

    showOfferFormForApp?.let { appId ->
        OfferFormDialog(
            defaultTitle = state.selectedApplication?.vacancyTitle.orEmpty(),
            onDismiss = { showOfferFormForApp = null },
            onSave = { req -> vm.createOffer(appId, req); showOfferFormForApp = null }
        )
    }

    showCancelInterview?.let { iv ->
        SimpleTwoFieldDialog(
            title = "Cancel interview",
            label1 = "Internal reason",
            label2 = "Message for candidate",
            onDismiss = { showCancelInterview = null },
            onSave = { r, m -> vm.cancelInterview(iv.id, r, m); showCancelInterview = null }
        )
    }

    showCompleteInterview?.let { iv ->
        CompleteInterviewDialog(
            onDismiss = { showCompleteInterview = null },
            onSave = { outcome, note -> vm.completeInterview(iv.id, outcome, note); showCompleteInterview = null }
        )
    }

    showWaiveItem?.let { (handoffId, item) ->
        SimpleOneFieldDialog(
            title = "Waive checklist item",
            label = "Reason for waiving \"${item.title}\"",
            onDismiss = { showWaiveItem = null },
            onSave = { reason -> vm.waiveOnboardingItem(handoffId, item.id, reason); showWaiveItem = null }
        )
    }

    state.previewFile?.let { (name, bytes) ->
        Dialog(onDismissRequest = vm::clearPreview, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                    SchoolOSTopBar(name, leading = { SchoolOSIconAction(onClick = vm::clearPreview, description = "Close", icon = Icons.Default.Close) })
                    ReceiptPreview(bytes)
                }
            }
        }
    }
}

@Composable
private fun VacancyDetailCard(v: CareerVacancyDto, state: CareersState, onEdit: () -> Unit, vm: CareersViewModel) {
    SchoolOSCard {
        Column(Modifier.padding(SchoolOSSpace.card), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(v.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                SchoolOSStatusPill(v.status.replace('_', ' '))
            }
            SchoolOSKeyValueRow("Department", v.department ?: "-")
            SchoolOSKeyValueRow("Type", v.employmentType ?: "-")
            SchoolOSKeyValueRow("Work mode", v.workMode ?: "-")
            SchoolOSKeyValueRow("Location", v.location ?: "-")
            v.description?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            if (state.can("CAREER_VACANCY_MANAGE")) {
                Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                    SchoolOSOutlinedButton(onClick = onEdit, enabled = !state.busy) { Text("Edit") }
                    if (v.status == "DRAFT") SchoolOSButton("Publish", { vm.vacancyAction(v.id, "publish") }, enabled = !state.busy)
                    if (v.status == "PUBLISHED") SchoolOSOutlinedButton(onClick = { vm.vacancyAction(v.id, "close") }, enabled = !state.busy) { Text("Close") }
                    if (v.status != "ARCHIVED") SchoolOSOutlinedButton(onClick = { vm.vacancyAction(v.id, "archive") }, enabled = !state.busy) { Text("Archive") }
                }
            }
        }
    }
}

@Composable
private fun ApplicationDetailCard(
    app: CareerApplicationDetailDto,
    state: CareersState,
    onChangeStatus: () -> Unit,
    onAddNote: () -> Unit,
    onAddReview: () -> Unit,
    onScheduleInterview: () -> Unit,
    onCreateOffer: () -> Unit,
    vm: CareersViewModel
) {
    Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
        SchoolOSCard {
            Column(Modifier.padding(SchoolOSSpace.card), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(app.fullName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    SchoolOSStatusPill(app.status.replace('_', ' '))
                }
                SchoolOSKeyValueRow("Vacancy", app.vacancyTitle ?: "-")
                SchoolOSKeyValueRow("Email", app.candidateEmail ?: "-")
                SchoolOSKeyValueRow("Phone", app.phoneSnapshot ?: app.candidatePhone ?: "-")
                app.coverLetter?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                if (state.can("CAREER_APPLICATION_MANAGE")) {
                    Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                        SchoolOSButton("Update status", onChangeStatus, enabled = !state.busy)
                        SchoolOSOutlinedButton(onClick = onAddNote, enabled = !state.busy) { Text("Note") }
                        SchoolOSOutlinedButton(onClick = onAddReview, enabled = !state.busy) { Text("Review") }
                    }
                }
            }
        }

        if (app.documents.isNotEmpty()) {
            SchoolOSSectionHeading("Documents", "${app.documents.size} attached")
            app.documents.forEach { doc ->
                SchoolOSListRow(
                    doc.originalFileName ?: doc.documentType ?: "Document",
                    listOfNotNull(doc.documentType, doc.contentType).joinToString(" · "),
                    icon = Icons.Default.Attachment,
                    onClick = { vm.previewApplicationDoc(app.id, doc.id, doc.originalFileName ?: "document") }
                )
            }
        }

        SchoolOSSectionHeading("Interviews", "${state.applicationInterviews.size} scheduled")
        if (state.can("CAREER_INTERVIEW_MANAGE")) {
            SchoolOSOutlinedButton(onClick = onScheduleInterview, enabled = !state.busy) { Text("Schedule interview") }
        }
        state.applicationInterviews.forEach { iv ->
            SchoolOSListRow(
                iv.mode,
                listOfNotNull(iv.scheduledStartAt?.take(16)?.replace('T', ' '), iv.status.replace('_', ' ')).joinToString(" · "),
                icon = Icons.Default.Event,
                onClick = { vm.openInterview(iv.id) }
            )
        }

        SchoolOSSectionHeading("Offers", "${state.applicationOffers.size} offer(s)")
        if (state.can("CAREER_OFFER_MANAGE")) {
            SchoolOSOutlinedButton(onClick = onCreateOffer, enabled = !state.busy) { Text("Create offer draft") }
        }
        state.applicationOffers.forEach { o ->
            SchoolOSCard {
                Column(Modifier.padding(SchoolOSSpace.card), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(o.roleTitleSnapshot ?: "Offer", style = MaterialTheme.typography.titleSmall)
                        SchoolOSStatusPill(o.status)
                    }
                    Text("${o.currency.orEmpty()} ${o.compensationAmount ?: 0.0} / ${o.paymentFrequency.orEmpty()}", style = MaterialTheme.typography.bodySmall)
                    if (state.can("CAREER_OFFER_MANAGE")) {
                        Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                            if (o.status == "DRAFT") SchoolOSButton("Send offer", { vm.sendOffer(app.id, o.id) }, enabled = !state.busy)
                            if (o.status == "DRAFT" || o.status == "SENT") SchoolOSOutlinedButton(onClick = { vm.revokeOffer(app.id, o.id, "Revoked from mobile") }, enabled = !state.busy) { Text("Revoke") }
                        }
                    }
                }
            }
        }

        if (state.applicationNotes.isNotEmpty()) {
            SchoolOSSectionHeading("Notes", "${state.applicationNotes.size}")
            state.applicationNotes.forEach { n ->
                SchoolOSListRow(n.note, n.createdAt?.take(16)?.replace('T', ' ').orEmpty(), icon = Icons.Default.Note)
            }
        }
        if (state.applicationReviews.isNotEmpty()) {
            SchoolOSSectionHeading("Reviews", "${state.applicationReviews.size}")
            state.applicationReviews.forEach { r ->
                SchoolOSListRow(r.recommendation ?: "Review", r.feedback, icon = Icons.Default.RateReview)
            }
        }
    }
}

@Composable
private fun InterviewDetailCard(
    iv: CareerInterviewDto,
    state: CareersState,
    onCancel: () -> Unit,
    onComplete: () -> Unit,
    vm: CareersViewModel
) {
    var evalComment by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
        SchoolOSCard {
            Column(Modifier.padding(SchoolOSSpace.card), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(iv.applicationCandidateName ?: iv.vacancyTitle ?: "Interview", style = MaterialTheme.typography.titleMedium)
                    SchoolOSStatusPill(iv.status.replace('_', ' '))
                }
                SchoolOSKeyValueRow("Mode", iv.mode)
                SchoolOSKeyValueRow("Start", iv.scheduledStartAt?.take(16)?.replace('T', ' ') ?: "-")
                SchoolOSKeyValueRow("End", iv.scheduledEndAt?.take(16)?.replace('T', ' ') ?: "-")
                iv.location?.let { SchoolOSKeyValueRow("Location", it) }
                iv.meetingUrl?.let { SchoolOSKeyValueRow("Meeting URL", it) }
                iv.attendanceOutcome?.let { SchoolOSKeyValueRow("Outcome", it.replace('_', ' ')) }
                if (state.can("CAREER_INTERVIEW_MANAGE")) {
                    Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                        if (iv.status == "DRAFT" || iv.status == "SCHEDULED") {
                            SchoolOSButton("Send invite", { vm.sendInvitation(iv.id) }, enabled = !state.busy)
                        }
                        if (iv.status !in setOf("CANCELLED", "COMPLETED")) {
                            SchoolOSOutlinedButton(onClick = onComplete, enabled = !state.busy) { Text("Complete") }
                            SchoolOSOutlinedButton(onClick = onCancel, enabled = !state.busy) { Text("Cancel") }
                        }
                    }
                }
            }
        }

        state.evaluationSummary?.let { summary ->
            SchoolOSSectionHeading("Evaluations", "${summary.submittedCount}/${summary.assignedCount} submitted")
            if (state.can("CAREER_EVALUATION_SUBMIT") && summary.myEvaluation?.status != "SUBMITTED") {
                SchoolOSCard {
                    Column(Modifier.padding(SchoolOSSpace.card), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                        OutlinedTextField(evalComment, { evalComment = it }, label = { Text("Overall evaluation comment") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                        SchoolOSButton("Submit evaluation", { vm.submitEvaluation(iv.id, evalComment) }, enabled = !state.busy && evalComment.isNotBlank())
                    }
                }
            }
            summary.submittedEvaluations.forEach { ev ->
                SchoolOSListRow(
                    "Score: ${ev.overallScoreComputed ?: "-"}",
                    ev.overallComment.orEmpty(),
                    icon = Icons.Default.FactCheck,
                    trailing = { SchoolOSStatusPill(ev.status ?: "SUBMITTED") }
                )
            }
        }
    }
}

@Composable
private fun OnboardingDetailCard(
    detail: CareerOnboardingDetail,
    evidence: List<CareerOnboardingEvidenceSummary>,
    state: CareersState,
    onWaive: (CareerOnboardingItemSummary) -> Unit,
    vm: CareersViewModel
) {
    val h = detail.handoff
    Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
        SchoolOSCard {
            Column(Modifier.padding(SchoolOSSpace.card), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(h.roleTitle, style = MaterialTheme.typography.titleMedium)
                    SchoolOSStatusPill(h.status.replace('_', ' '))
                }
                SchoolOSKeyValueRow("Candidate", h.candidateName ?: "-")
                SchoolOSKeyValueRow("Start date", h.proposedStartDate ?: "-")
                if (state.can("CAREER_ONBOARDING_APPROVE") && h.status !in setOf("APPROVED", "CANCELLED")) {
                    Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                        SchoolOSButton("Approve", { vm.approveOnboarding(h.id, "Approved on mobile") }, enabled = !state.busy)
                        SchoolOSOutlinedButton(onClick = { vm.cancelOnboarding(h.id, "Cancelled on mobile") }, enabled = !state.busy) { Text("Cancel") }
                    }
                }
            }
        }

        SchoolOSSectionHeading("Checklist", "${detail.items.size} items")
        detail.items.forEach { item ->
            SchoolOSCard {
                Column(Modifier.padding(SchoolOSSpace.card), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(item.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        SchoolOSStatusPill(item.status.replace('_', ' '))
                    }
                    item.description?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    if (state.can("CAREER_ONBOARDING_MANAGE") && item.status != "WAIVED") {
                        Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                            if (item.status != "COMPLETED") {
                                SchoolOSOutlinedButton(onClick = { vm.setOnboardingItemStatus(h.id, item.id, "COMPLETED") }, enabled = !state.busy) { Text("Complete") }
                            }
                            if (state.can("CAREER_ONBOARDING_APPROVE")) {
                                SchoolOSTextButton(onClick = { onWaive(item) }, enabled = !state.busy) { Text("Waive") }
                            }
                        }
                    }
                }
            }
        }

        SchoolOSSectionHeading("Evidence", "${evidence.size} file(s)")
        if (state.can("CAREER_ONBOARDING_MANAGE")) {
            ReceiptPicker(enabled = !state.busy, onPicked = { name, bytes -> vm.uploadEvidence(h.id, null, name, bytes) }, onError = {})
        }
        evidence.forEach { ev ->
            SchoolOSListRow(
                ev.fileName,
                listOfNotNull(if (ev.verifiedAt != null) "Verified" else "Unverified", ev.verificationNote).joinToString(" · "),
                icon = Icons.Default.Description,
                onClick = { vm.previewEvidence(h.id, ev.id, ev.fileName) },
                trailing = {
                    if (state.can("CAREER_ONBOARDING_MANAGE") && ev.verifiedAt == null) {
                        TextButton(onClick = { vm.verifyEvidence(h.id, ev.id, "Verified on mobile") }, enabled = !state.busy) { Text("Verify") }
                    }
                }
            )
        }
    }
}

@Composable
private fun VacancyFormDialog(
    initial: CareerVacancyDto?,
    branchId: String?,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (CareerVacancyRequest) -> Unit
) {
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var department by remember { mutableStateOf(initial?.department.orEmpty()) }
    var employmentType by remember { mutableStateOf(initial?.employmentType ?: "FULL_TIME") }
    var description by remember { mutableStateOf(initial?.description.orEmpty()) }
    var location by remember { mutableStateOf(initial?.location.orEmpty()) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(if (initial == null) "New vacancy" else "Edit vacancy") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                OutlinedTextField(title, { title = it }, label = { Text("Title *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(department, { department = it }, label = { Text("Department") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(employmentType, { employmentType = it }, label = { Text("Employment type *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(location, { location = it }, label = { Text("Location") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(description, { description = it }, label = { Text("Description *") }, minLines = 3, modifier = Modifier.fillMaxWidth())
            }
        },
        dismissButton = { SchoolOSTextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") } },
        confirmButton = {
            SchoolOSButton(
                "Save",
                enabled = !busy && title.isNotBlank() && employmentType.isNotBlank() && description.isNotBlank(),
                onClick = {
                    onSave(
                        CareerVacancyRequest(
                            title = title.trim(),
                            department = department.trim().ifBlank { null },
                            employmentType = employmentType.trim(),
                            location = location.trim().ifBlank { null },
                            description = description.trim(),
                            branchId = initial?.branchId ?: branchId
                        )
                    )
                }
            )
        }
    )
}

@Composable
private fun StatusUpdateDialog(current: String, onDismiss: () -> Unit, onSave: (String, String?) -> Unit) {
    val statuses = listOf("SUBMITTED", "UNDER_REVIEW", "SHORTLISTED", "INTERVIEW", "OFFERED", "HIRED", "REJECTED")
    var selected by remember { mutableStateOf(current) }
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Update application status") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                statuses.forEach { s ->
                    FilterChip(selected = selected == s, onClick = { selected = s }, label = { Text(s.replace('_', ' ')) })
                }
                OutlinedTextField(note, { note = it }, label = { Text("Note (optional)") }, modifier = Modifier.fillMaxWidth())
            }
        },
        dismissButton = { SchoolOSTextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = { SchoolOSButton("Save", onClick = { onSave(selected, note.ifBlank { null }) }) }
    )
}

@Composable
private fun ScheduleInterviewDialog(onDismiss: () -> Unit, onSave: (CareerInterviewCreateRequest) -> Unit) {
    var mode by remember { mutableStateOf("ONLINE") }
    var start by remember { mutableStateOf("2026-12-22T10:00:00Z") }
    var end by remember { mutableStateOf("2026-12-22T11:00:00Z") }
    var location by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Schedule interview") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs)) {
                    listOf("ONLINE", "PHYSICAL", "PHONE").forEach { m ->
                        FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m) })
                    }
                }
                OutlinedTextField(start, { start = it }, label = { Text("Start (ISO-8601 UTC)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(end, { end = it }, label = { Text("End (ISO-8601 UTC)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(location, { location = it }, label = { Text("Location (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(url, { url = it }, label = { Text("Meeting URL (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        dismissButton = { SchoolOSTextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = {
            SchoolOSButton(
                "Schedule",
                enabled = start.isNotBlank() && end.isNotBlank(),
                onClick = {
                    onSave(
                        CareerInterviewCreateRequest(
                            mode = mode,
                            scheduledStartAt = start.trim(),
                            scheduledEndAt = end.trim(),
                            location = location.trim().ifBlank { null },
                            meetingUrl = url.trim().ifBlank { null }
                        )
                    )
                }
            )
        }
    )
}

@Composable
private fun OfferFormDialog(defaultTitle: String, onDismiss: () -> Unit, onSave: (CareerOfferRequest) -> Unit) {
    var roleTitle by remember { mutableStateOf(defaultTitle) }
    var amount by remember { mutableStateOf("") }
    var currency by remember { mutableStateOf("NGN") }
    var startDate by remember { mutableStateOf("2027-01-15") }
    var expiryDate by remember { mutableStateOf("2027-01-05") }
    var terms by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create offer draft") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                OutlinedTextField(roleTitle, { roleTitle = it }, label = { Text("Role title *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                    OutlinedTextField(currency, { currency = it }, label = { Text("Currency") }, singleLine = true, modifier = Modifier.weight(0.35f))
                    OutlinedTextField(amount, { amount = it }, label = { Text("Amount *") }, singleLine = true, modifier = Modifier.weight(0.65f))
                }
                OutlinedTextField(startDate, { startDate = it }, label = { Text("Proposed start (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(expiryDate, { expiryDate = it }, label = { Text("Expiry date (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(terms, { terms = it }, label = { Text("Candidate terms *") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            }
        },
        dismissButton = { SchoolOSTextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = {
            val comp = amount.toDoubleOrNull()
            SchoolOSButton(
                "Create",
                enabled = roleTitle.isNotBlank() && comp != null && comp >= 0.0 && terms.isNotBlank(),
                onClick = {
                    onSave(
                        CareerOfferRequest(
                            roleTitleSnapshot = roleTitle.trim(),
                            employmentType = "FULL_TIME",
                            compensationAmount = comp ?: 0.0,
                            currency = currency.trim().uppercase().ifBlank { "NGN" },
                            paymentFrequency = "MONTHLY",
                            proposedStartDate = startDate.trim(),
                            expiryDate = expiryDate.trim(),
                            candidateTerms = terms.trim()
                        )
                    )
                }
            )
        }
    )
}

@Composable
private fun CompleteInterviewDialog(onDismiss: () -> Unit, onSave: (String, String?) -> Unit) {
    val outcomes = listOf("COMPLETED", "CANDIDATE_PRESENT", "CANDIDATE_ABSENT", "INTERVIEWER_ABSENT")
    var selected by remember { mutableStateOf("COMPLETED") }
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Complete interview") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                outcomes.forEach { o -> FilterChip(selected = selected == o, onClick = { selected = o }, label = { Text(o.replace('_', ' ')) }) }
                OutlinedTextField(note, { note = it }, label = { Text("Note (optional)") }, modifier = Modifier.fillMaxWidth())
            }
        },
        dismissButton = { SchoolOSTextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = { SchoolOSButton("Save", onClick = { onSave(selected, note.ifBlank { null }) }) }
    )
}

@Composable
private fun SimpleOneFieldDialog(title: String, label: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var value by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(value, { value = it }, label = { Text(label) }, modifier = Modifier.fillMaxWidth(), minLines = 2) },
        dismissButton = { SchoolOSTextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = { SchoolOSButton("Save", enabled = value.isNotBlank(), onClick = { onSave(value.trim()) }) }
    )
}

@Composable
private fun SimpleTwoFieldDialog(title: String, label1: String, label2: String, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var v1 by remember { mutableStateOf("") }
    var v2 by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                OutlinedTextField(v1, { v1 = it }, label = { Text(label1) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(v2, { v2 = it }, label = { Text(label2) }, modifier = Modifier.fillMaxWidth(), minLines = 2)
            }
        },
        dismissButton = { SchoolOSTextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = { SchoolOSButton("Save", enabled = v1.isNotBlank(), onClick = { onSave(v1.trim(), v2.trim()) }) }
    )
}
