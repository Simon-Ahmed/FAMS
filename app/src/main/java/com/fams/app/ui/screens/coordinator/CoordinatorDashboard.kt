package com.fams.app.ui.screens.coordinator

import androidx.activity.compose.BackHandler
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
import com.fams.app.ui.i18n.LocalAppStrings
import com.fams.app.ui.shared.profile.AppSettingsScreen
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

enum class CoordinatorSetupAction {
    ACADEMIC_PERIOD,
    STREAMS,
    SECTIONS,
    SUBJECTS,
    TEACHERS,
    TEACHER_ASSIGNMENTS,
    STUDENTS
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
    var selectedUsersSubTab by rememberSaveable { mutableIntStateOf(0) }
    var requestedScheduleStep by rememberSaveable { mutableIntStateOf(0) }
    var scheduleNavigationRequest by rememberSaveable { mutableIntStateOf(0) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showPlacementManager by rememberSaveable { mutableStateOf(false) }
    val saveableStateHolder = rememberSaveableStateHolder()
    val snackbarHostState = remember { SnackbarHostState() }
    val strings = LocalAppStrings.current

    BackHandler(enabled = showSettings || showPlacementManager) {
        if (showPlacementManager) showPlacementManager = false
        else if (showSettings) showSettings = false
    }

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

    if (showPlacementManager) {
        PlacementManagerScreen(
            onBack = {
                showPlacementManager = false
                viewModel.loadAll()
            }
        )
        return
    }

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
                            text = if (showSettings) strings.settings
                            else "FAMS Coordinator • ${selectedTab.label}",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                },
                navigationIcon = {
                    if (showSettings) {
                        IconButton(onClick = { showSettings = false }) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                        }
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
            if (!showSettings) {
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
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            if (showSettings) {
                AppSettingsScreen(
                    onSignOut = onSignOut
                )
            } else {
                saveableStateHolder.SaveableStateProvider(selectedTab) {
                    when (selectedTab) {
                    CoordinatorTab.Home -> CoordinatorHomeTab(
                        uiState = uiState,
                        onNavigateToAttendance = { selectedTab = CoordinatorTab.Attendance },
                        onNavigateToPlacement = { showPlacementManager = true },
                        onNavigateToSchedule = {
                            requestedScheduleStep = 3
                            scheduleNavigationRequest++
                            selectedTab = CoordinatorTab.Schedule
                        },
                        onNavigateToSetupAction = { action ->
                            when (action) {
                                CoordinatorSetupAction.SECTIONS -> selectedTab = CoordinatorTab.Sections
                                CoordinatorSetupAction.ACADEMIC_PERIOD -> {
                                    requestedScheduleStep = 0
                                    scheduleNavigationRequest++
                                    selectedTab = CoordinatorTab.Schedule
                                }
                                CoordinatorSetupAction.STREAMS -> {
                                    requestedScheduleStep = 0
                                    scheduleNavigationRequest++
                                    selectedTab = CoordinatorTab.Schedule
                                }
                                CoordinatorSetupAction.SUBJECTS -> {
                                    requestedScheduleStep = 1
                                    scheduleNavigationRequest++
                                    selectedTab = CoordinatorTab.Schedule
                                }
                                CoordinatorSetupAction.TEACHERS -> {
                                    selectedUsersSubTab = 1
                                    selectedTab = CoordinatorTab.Users
                                }
                                CoordinatorSetupAction.TEACHER_ASSIGNMENTS -> {
                                    selectedTab = if (uiState.teachers.isEmpty()) {
                                        selectedUsersSubTab = 1
                                        CoordinatorTab.Users
                                    } else {
                                        requestedScheduleStep = 2
                                        scheduleNavigationRequest++
                                        CoordinatorTab.Schedule
                                    }
                                }
                                CoordinatorSetupAction.STUDENTS -> {
                                    selectedUsersSubTab = 0
                                    selectedTab = CoordinatorTab.Users
                                }
                            }
                        }
                    )
                    CoordinatorTab.Users -> CoordinatorUsersTab(
                        uiState = uiState,
                        viewModel = viewModel,
                        selectedSubTab = selectedUsersSubTab,
                        onSubTabSelected = { selectedUsersSubTab = it }
                    )
                    CoordinatorTab.Sections -> SectionsTab(uiState, viewModel)
                    CoordinatorTab.Attendance -> CoordinatorAttendanceTab(uiState, viewModel)
                    CoordinatorTab.Schedule -> ScheduleScreen(
                        initialStep = requestedScheduleStep,
                        navigationRequest = scheduleNavigationRequest,
                        onActivePeriodChanged = { viewModel.loadAll() },
                        onAcademicStructureChanged = { viewModel.loadAll() },
                        onNavigateToSections = { selectedTab = CoordinatorTab.Sections }
                    )
                    }
                }
            }
            if (!showSettings) {
                Surface(
                    onClick = { showSettings = true },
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
                            imageVector = Icons.Default.Settings,
                            contentDescription = strings.settings,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CoordinatorUsersTab(
    uiState: CoordinatorUiState,
    viewModel: CoordinatorViewModel,
    selectedSubTab: Int,
    onSubTabSelected: (Int) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = selectedSubTab) {
            Tab(selected = selectedSubTab == 0, onClick = { onSubTabSelected(0) }, text = { Text("Students") })
            Tab(selected = selectedSubTab == 1, onClick = { onSubTabSelected(1) }, text = { Text("Teachers") })
        }
        when (selectedSubTab) {
            0 -> StudentsTab(uiState, viewModel)
            1 -> TeachersTab(uiState, viewModel)
        }
    }
}
