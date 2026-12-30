package com.empuci.schoolmgt.feature.library

import androidx.lifecycle.ViewModelStore
import com.empuci.schoolmgt.core.network.SchoolApiConfig
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.security.SessionStore
import com.empuci.schoolmgt.core.security.UserSession
import com.empuci.schoolmgt.core.scanning.ScanInputSource
import com.empuci.schoolmgt.feature.auth.data.AuthApi
import com.empuci.schoolmgt.feature.auth.data.model.RoleAssignmentDto
import com.empuci.schoolmgt.feature.auth.data.model.RoleDto
import com.empuci.schoolmgt.feature.auth.data.model.ScopeDto
import com.empuci.schoolmgt.feature.auth.data.model.ScopedEntityDto
import com.empuci.schoolmgt.feature.auth.data.model.UserDto
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LibraryScanViewModelTest {
    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun cameraAndHidResolveThroughSamePathWithoutIssuingOrReturningBooks() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val repository = FakeLibraryRepository()
        val (viewModel, store) = viewModel(repository)
        try {
        runCurrent()
        assertTrue(viewModel.state.value.branch == BRANCH && !viewModel.state.value.loading)
        viewModel.openStudentScan()

        viewModel.onStudentQrDetected("CAMERA-ID")
        runCurrent()
        assertEquals("CAMERA-ID", viewModel.state.value.studentScanResult?.reference)

        val hidEvents = viewModel.scanCoordinatorForInput.feedText(
            "HID-ID\r",
            ScanInputSource.USB_HID,
            System.currentTimeMillis(),
        )
        viewModel.onStudentHidScanEvents(hidEvents)
        runCurrent()
        assertEquals("HID-ID", viewModel.state.value.studentScanResult?.reference)

        assertEquals(listOf("CAMERA-ID", "HID-ID"), repository.resolvedIdentifiers)
        assertEquals(0, repository.issueCalls)
        assertEquals(0, repository.returnCalls)
        viewModel.closeStudentScan()
        assertTrue(!viewModel.state.value.studentScanOpen)
        } finally {
            store.clear()
            Dispatchers.resetMain()
        }
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun unknownIdentifierAndClosingDuringResolutionDoNotSelectOrMutateLoans() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val repository = FakeLibraryRepository().apply { failResolution = true }
        val (viewModel, store) = viewModel(repository)
        try {
        runCurrent()
        assertTrue(viewModel.state.value.branch == BRANCH && !viewModel.state.value.loading)
        viewModel.openStudentScan()
        viewModel.onStudentQrDetected("UNKNOWN-ID")
        runCurrent()
        assertTrue(viewModel.state.value.studentScanError != null)
        assertNull(viewModel.state.value.borrower)
        assertEquals(0, repository.issueCalls)
        assertEquals(0, repository.returnCalls)

        repository.failResolution = false
        val pending = CompletableDeferred<BorrowerChoice>()
        repository.pendingResolution = pending
        viewModel.rearmStudentScan()
        viewModel.onStudentQrDetected("PENDING-ID")
        runCurrent()
        assertTrue(viewModel.state.value.studentScanProcessing)
        viewModel.closeStudentScan()
        pending.complete(BorrowerChoice(STUDENT, "Ada Lovelace", "PENDING-ID"))
        runCurrent()

        assertNull(viewModel.state.value.studentScanResult)
        assertNull(viewModel.state.value.borrower)
        assertEquals(0, repository.issueCalls)
        assertEquals(0, repository.returnCalls)
        } finally {
            store.clear()
            Dispatchers.resetMain()
        }
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun issuingAndReturningStillRequireExplicitViewModelActions() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val repository = FakeLibraryRepository()
        val (viewModel, store) = viewModel(repository)
        try {
        runCurrent()
        assertTrue(viewModel.state.value.branch == BRANCH && !viewModel.state.value.loading)
        viewModel.openStudentScan()
        viewModel.onStudentQrDetected("CONFIRMED-STUDENT")
        runCurrent()
        assertTrue(viewModel.state.value.borrower != null)
        assertEquals(0, repository.issueCalls)
        assertEquals(0, repository.returnCalls)

        viewModel.openBook(BOOK)
        runCurrent()
        assertTrue(viewModel.state.value.selectedBook != null)
        viewModel.issue(repository.bookRecord, STUDENT, BorrowerType.STUDENT, "2030-01-01")
        runCurrent()
        assertEquals(1, repository.issueCalls)
        assertEquals(0, repository.returnCalls)

        viewModel.tab(LibraryTab.LOANS)
        runCurrent()
        assertTrue(!viewModel.state.value.loading && viewModel.state.value.loans.isNotEmpty())
        viewModel.returnBook(repository.loanRecord)
        runCurrent()
        assertEquals(1, repository.returnCalls)
        assertEquals(1, repository.issueCalls)
        } finally {
            store.clear()
            Dispatchers.resetMain()
        }
    }

    private suspend fun viewModel(repository: LibraryRepository): Pair<LibraryViewModel, ViewModelStore> {
        SchoolApiConfig.configure("https://api.school.test")
        val http = HttpClient(MockEngine) {
            engine {
                addHandler {
                    respond("{}", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                }
            }
        }
        val session = UserSession(
            "school",
            "access",
            "refresh",
            UserDto(
                "user",
                "staff@school.test",
                "Staff",
                "Member",
                organizationId = "org",
                assignments = listOf(
                    RoleAssignmentDto(
                        "assignment",
                        RoleDto("role", "LIBRARY_STAFF"),
                        ScopeDto("BRANCH", organization = ScopedEntityDto("org"), branch = ScopedEntityDto(BRANCH)),
                    ),
                ),
            ),
        )
        val store = object : SessionStore {
            override suspend fun save(session: UserSession) = Unit
            override suspend fun load(): UserSession = session
            override suspend fun clear() = Unit
        }
        val manager = SessionManager(store, AuthApi(http))
        manager.openSession(session)
        val viewModel = LibraryViewModel(repository, manager)
        return viewModel to ViewModelStore().apply { put("library", viewModel) }
    }

    private class FakeLibraryRepository : LibraryRepository {
        val resolvedIdentifiers = mutableListOf<String>()
        var failResolution = false
        var pendingResolution: CompletableDeferred<BorrowerChoice>? = null
        var issueCalls = 0
        var returnCalls = 0
        val bookRecord = LibraryBook(BOOK, "Book", "Author", "", "", null, 2, 2, false, BRANCH)
        val loanRecord = LibraryLoan(LOAN, BOOK, "Book", STUDENT, "2030-01-01", null, null, "ISSUED", BRANCH)

        override suspend fun books(archived: Boolean, page: Int) = LibraryPage(emptyList<LibraryBook>(), page, false)
        override suspend fun book(id: String) = bookRecord
        override suspend fun save(draft: BookDraft) = bookRecord
        override suspend fun archive(id: String) = bookRecord
        override suspend fun issue(id: String, borrower: String, borrowerType: BorrowerType, due: String): LibraryLoan {
            issueCalls++
            return loanRecord
        }
        override suspend fun loans(page: Int) = LibraryPage(listOf(loanRecord), page, false)
        override suspend fun returnBook(id: String): LibraryLoan {
            returnCalls++
            return loanRecord.copy(status = "RETURNED")
        }
        override suspend fun report() = LibraryReport(0, 0, 0, 0, 0, null)
        override suspend fun resolveStudent(identifier: String): BorrowerChoice {
            resolvedIdentifiers += identifier
            if (failResolution) error("unknown student")
            return pendingResolution?.await() ?: BorrowerChoice(STUDENT, "Ada Lovelace", identifier)
        }
    }

    private companion object {
        const val BRANCH = "20000000-0000-4000-8000-000000000001"
        const val STUDENT = "30000000-0000-4000-8000-000000000001"
        const val BOOK = "40000000-0000-4000-8000-000000000001"
        const val LOAN = "50000000-0000-4000-8000-000000000001"
    }
}
