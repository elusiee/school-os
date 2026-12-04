
package com.empuci.schoolmgt

import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*

// Compose Layout
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize

// Material 3 Components
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator

// Compose Runtime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope

// Alignment and Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

// Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle

// Coroutines
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import com.empuci.schoolmgt.feature.attendance.data.AttendanceSyncCoordinator
import com.empuci.schoolmgt.feature.attendance.data.rememberAttendanceQueueStore

// Koin Dependency Injection
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

// SchoolOS Security
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.security.SessionState
import com.empuci.schoolmgt.core.ui.theme.SchoolMgtTheme

// SchoolOS Screens
import com.empuci.schoolmgt.feature.auth.presentation.LoginScreen
import com.empuci.schoolmgt.feature.auth.presentation.LoginViewModel
import com.empuci.schoolmgt.core.ui.components.SchoolOSCampusShell
import com.empuci.schoolmgt.feature.dashboard.presentation.DashboardRoute
@Composable
fun App() {
    SchoolMgtTheme {

        val scope = rememberCoroutineScope()

        val sessionManager = koinInject<SessionManager>()
        val attendanceSync = koinInject<AttendanceSyncCoordinator>()
        val attendanceStore = rememberAttendanceQueueStore()
        LaunchedEffect(attendanceSync, attendanceStore) {
            attendanceSync.bind(attendanceStore)
            while (true) {
                attendanceSync.syncOnce()
                delay(25_000L)
            }
        }
        LaunchedEffect(attendanceSync, sessionManager) {
            sessionManager.activeBranchId.collect { attendanceSync.syncOnce() }
        }

        val sessionState by sessionManager.state
            .collectAsStateWithLifecycle()

        LaunchedEffect(sessionManager) {
            sessionManager.restoreSession()
        }

        when (val current = sessionState) {

            SessionState.Loading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }

            SessionState.SignedOut -> {
                val loginViewModel =
                    koinViewModel<LoginViewModel>()

                LoginScreen(
                    viewModel = loginViewModel
                )
            }

            is SessionState.SignedIn -> {
                SchoolOSCampusShell(session = current.session) {
                    com.empuci.schoolmgt.feature.legal.LegalGate {
                        com.empuci.schoolmgt.feature.subscription.presentation.SubscriptionGate {
                            DashboardRoute(current.session)
                        }
                    }
                }
            }


            is SessionState.RestoreFailed -> {
                Column {
                    Text(current.message)

                    SchoolOSButton(onClick = {
                            scope.launch {
                                sessionManager.restoreSession()
                            }
                        }) {
                        Text("Retry")
                    }

                    SchoolOSOutlinedButton(onClick = {
                            scope.launch {
                                sessionManager.logout()
                            }
                        }) {
                        Text("Sign out on this device")
                    }
                }
            }

        }
    }
}
