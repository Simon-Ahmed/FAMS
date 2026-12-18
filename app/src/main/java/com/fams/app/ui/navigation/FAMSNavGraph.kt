package com.fams.app.ui.navigation

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.fams.app.domain.model.UserRole
import com.fams.app.ui.screens.auth.ChangePasswordScreen
import com.fams.app.ui.screens.auth.LoginScreen
import com.fams.app.ui.screens.coordinator.CoordinatorDashboard
import com.fams.app.ui.screens.teacher.TeacherDashboard
import com.fams.app.ui.screens.student.StudentDashboard
import com.fams.app.ui.screens.classrep.ClassRepDashboard
import com.fams.app.ui.session.ProfileErrorReason
import com.fams.app.ui.session.SessionState
import com.fams.app.ui.session.SessionViewModel

@Composable
fun FAMSNavGraph(
    navController: NavHostController,
    startDestination: String,
    isDarkTheme: Boolean,
    onThemeToggle: () -> Unit,
    sessionViewModel: SessionViewModel
) {
    val sessionState by sessionViewModel.sessionState.collectAsState()

    LaunchedEffect(sessionState) {
        val targetRoute = when (val state = sessionState) {
            is SessionState.Unauthenticated -> NavRoutes.LOGIN
            is SessionState.Authenticated -> if (state.user.mustChangePassword) {
                NavRoutes.CHANGE_PASSWORD
            } else {
                when (state.user.role) {
                    UserRole.COORDINATOR -> NavRoutes.COORDINATOR_DASHBOARD
                    UserRole.TEACHER -> NavRoutes.TEACHER_DASHBOARD
                    UserRole.STUDENT -> NavRoutes.STUDENT_DASHBOARD
                    UserRole.CLASS_REP -> NavRoutes.CLASS_REP_DASHBOARD
                }
            }
            SessionState.Loading, is SessionState.ProfileError -> null
        }

        if (targetRoute != null && navController.currentDestination?.route != targetRoute) {
            navController.navigate(targetRoute) {
                launchSingleTop = true
                popUpTo(0) { inclusive = true }
            }
        }
    }

    NavHost(navController = navController, startDestination = startDestination) {

        composable(NavRoutes.LOGIN) {
            // SessionViewModel observes AuthStateListener and drives post-login routing.
            LoginScreen(onLoginSuccess = {})
        }

        composable(NavRoutes.CHANGE_PASSWORD) {
            ChangePasswordScreen(
                onPasswordChanged = { sessionViewModel.retryProfileLoad() },
                onSignOut = { sessionViewModel.signOut() }
            )
        }

        composable(NavRoutes.COORDINATOR_DASHBOARD) {
            CoordinatorDashboard(
                isDarkTheme = isDarkTheme,
                onThemeToggle = onThemeToggle,
                onSignOut = { sessionViewModel.signOut() }
            )
        }

        composable(NavRoutes.TEACHER_DASHBOARD) {
            TeacherDashboard(
                isDarkTheme = isDarkTheme,
                onThemeToggle = onThemeToggle,
                onSignOut = { sessionViewModel.signOut() }
            )
        }

        composable(NavRoutes.STUDENT_DASHBOARD) {
            StudentDashboard(
                isDarkTheme = isDarkTheme,
                onThemeToggle = onThemeToggle,
                onSignOut = { sessionViewModel.signOut() }
            )
        }

        composable(NavRoutes.CLASS_REP_DASHBOARD) {
            ClassRepDashboard(
                isDarkTheme = isDarkTheme,
                onThemeToggle = onThemeToggle,
                onSignOut = { sessionViewModel.signOut() }
            )
        }
    }

    when (val state = sessionState) {
        SessionState.Loading -> {
            Surface(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        }
        is SessionState.ProfileError -> {
            Surface(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "Account Access Issue",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    if (state.reason == ProfileErrorReason.NETWORK_OR_FIRESTORE_ERROR) {
                        Button(
                            onClick = { sessionViewModel.retryProfileLoad() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Retry")
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    OutlinedButton(
                        onClick = { sessionViewModel.signOut() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Sign Out")
                    }
                }
            }
        }
        SessionState.Unauthenticated, is SessionState.Authenticated -> Unit
    }
}
