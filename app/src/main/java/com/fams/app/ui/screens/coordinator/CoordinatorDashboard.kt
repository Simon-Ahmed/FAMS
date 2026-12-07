package com.fams.app.ui.screens.coordinator

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fams.app.ui.components.AccessibilitySettingsCard
import com.fams.app.ui.i18n.LocalAppStrings
import com.fams.app.ui.theme.DbuGold

enum class CoordinatorTab(
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Home("Home", Icons.Default.Dashboard),
    Users("Users", Icons.Default.People),
    Sections("Sections", Icons.Default.GridView),
    Attendance("Attendance", Icons.Default.HowToReg),
    Schedule("Schedule", Icons.Default.CalendarMonth)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoordinatorDashboard(
    isDarkTheme: Boolean,
    onThemeToggle: () -> Unit,
    onSignOut: () -> Unit,
    viewModel: CoordinatorViewModel = viewModel(factory = CoordinatorViewModel.Factory)
) {
    val uiState by viewModel.uiState.collectAsState()
    var selectedTab by rememberSaveable { mutableStateOf(CoordinatorTab.Home) }
    val saveableStateHolder = rememberSaveableStateHolder()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.errorMessage, uiState.successMessage) {
        val msg = uiState.errorMessage ?: uiState.successMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessages()
        }
    }

    uiState.generatedCredential?.let { (email, password) ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Account Created") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Share these login credentials with the user:")
                    OutlinedCard {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Email:", style = MaterialTheme.typography.labelLarge)
                            Text(email, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(4.dp))
                            Text("Password:", style = MaterialTheme.typography.labelLarge)
                            Text(password, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Text(
                        "Share this temporary password securely. The user will be required to change it on first sign-in.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = { viewModel.clearMessages() }) { Text("Done") }
            }
        )
    }

    val tabs = CoordinatorTab.entries
    var showAccessibilitySheet by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "ደብረ ብርሃን ዩኒቨርሲቲ • DEBRE BIRHAN UNIVERSITY",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                        )
                        Text(
                            text = "FAMS Coordinator • ${selectedTab.label}",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onThemeToggle) {
                        Icon(
                            imageVector = if (isDarkTheme) Icons.Default.LightMode
                                          else Icons.Default.DarkMode,
                            contentDescription = "Toggle theme"
                        )
                    }
                    IconButton(onClick = onSignOut) {
                        Icon(Icons.Default.Logout, contentDescription = "Sign out")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        },
        bottomBar = {
            val strings = LocalAppStrings.current
            NavigationBar {
                tabs.forEach { tab ->
                    val labelText = when (tab) {
                        CoordinatorTab.Home -> strings.home
                        CoordinatorTab.Users -> strings.users
                        CoordinatorTab.Sections -> strings.sections
                        CoordinatorTab.Attendance -> strings.attendance
                        CoordinatorTab.Schedule -> strings.schedule
                    }
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        icon = { Icon(tab.icon, contentDescription = labelText) },
                        label = {
                            Text(
                                text = labelText,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            saveableStateHolder.SaveableStateProvider(selectedTab) {
                when (selectedTab) {
                    CoordinatorTab.Home -> CoordinatorHomeTab(
                        uiState = uiState,
                        onNavigateToAttendance = { selectedTab = CoordinatorTab.Attendance }
                    )
                    CoordinatorTab.Users -> CoordinatorUsersTab(uiState, viewModel)
                    CoordinatorTab.Sections -> SectionsTab(uiState, viewModel)
                    CoordinatorTab.Attendance -> CoordinatorAttendanceTab(uiState, viewModel)
                    CoordinatorTab.Schedule -> ScheduleScreen()
                }
            }
            Surface(
                onClick = { showAccessibilitySheet = true },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 6.dp)
                    .size(44.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                border = BorderStroke(2.dp, DbuGold),
                shadowElevation = 6.dp
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.AccessibilityNew,
                        contentDescription = "Accessibility & Language",
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }

    if (showAccessibilitySheet) {
        ModalBottomSheet(onDismissRequest = { showAccessibilitySheet = false }) {
            Box(modifier = Modifier.padding(16.dp)) {
                AccessibilitySettingsCard()
            }
        }
    }
}

@Composable
private fun CoordinatorUsersTab(
    uiState: CoordinatorUiState,
    viewModel: CoordinatorViewModel
) {
    var subTab by rememberSaveable { mutableIntStateOf(0) }
    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = subTab) {
            Tab(selected = subTab == 0, onClick = { subTab = 0 }, text = { Text("Students") })
            Tab(selected = subTab == 1, onClick = { subTab = 1 }, text = { Text("Teachers") })
        }
        when (subTab) {
            0 -> StudentsTab(uiState, viewModel)
            1 -> TeachersTab(uiState, viewModel)
        }
    }
}
