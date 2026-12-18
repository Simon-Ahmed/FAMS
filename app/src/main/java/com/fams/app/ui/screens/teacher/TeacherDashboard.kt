package com.fams.app.ui.screens.teacher

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import com.fams.app.ui.components.NotificationsSheet
import com.fams.app.ui.i18n.LocalAppStrings
import com.fams.app.ui.shared.profile.AppSettingsScreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeacherDashboard(
    isDarkTheme: Boolean,
    onThemeToggle: () -> Unit,
    onSignOut: () -> Unit,
    viewModel: TeacherViewModel = viewModel(factory = TeacherViewModel.Factory)
) {
    val state by viewModel.state.collectAsState()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showNotifications by remember { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val saveableStateHolder = rememberSaveableStateHolder()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.successMessage, state.errorMessage) {
        val msg = state.successMessage ?: state.errorMessage
        if (msg != null) { snackbarHostState.showSnackbar(msg); viewModel.clearMessages() }
    }

    // Handle quick action navigation from Home screen
    LaunchedEffect(state.quickActionTab) {
        state.quickActionTab?.let { tab ->
            if (drawerState.isOpen) drawerState.close()
            showSettings = false
            selectedTab = tab
            viewModel.clearQuickAction()
        }
    }

    val strings = LocalAppStrings.current
    BackHandler(enabled = showSettings) { showSettings = false }

    val tabs = listOf(
        strings.home to Icons.Default.Home,
        strings.schedule to Icons.Default.CalendarMonth,
        strings.classes to Icons.Default.School,
        "Analytics" to Icons.Default.BarChart,
        strings.chat to Icons.Default.Chat
    )
    val activeTab = selectedTab.coerceIn(tabs.indices)
    LaunchedEffect(selectedTab) {
        if (selectedTab != activeTab) selectedTab = activeTab
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                TeacherProfileScreen(
                    state = state,
                    onUpdateProfile = viewModel::updateProfile,
                    onOpenSettings = {
                        scope.launch {
                            drawerState.close()
                            showSettings = true
                        }
                    }
                )
            }
        }
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(if (showSettings) strings.settings else tabs[activeTab].first) },
                    navigationIcon = {
                        if (showSettings) {
                            IconButton(onClick = { showSettings = false }) {
                                Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                            }
                        }
                    },
                    actions = {
                        BadgedBox(badge = {
                            val unread = state.notifications.count { !it.isRead }
                            if (unread > 0) Badge { Text(unread.toString()) }
                        }) {
                            IconButton(onClick = { showNotifications = true }) {
                                Icon(Icons.Default.Notifications, contentDescription = "Notifications")
                            }
                        }
                        IconButton(onClick = {
                            scope.launch {
                                if (drawerState.isOpen) drawerState.close() else drawerState.open()
                            }
                        }) {
                            Icon(Icons.Default.Person, contentDescription = "Profile")
                        }
                        IconButton(onClick = onThemeToggle) {
                            Icon(
                                if (isDarkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                                contentDescription = "Toggle theme"
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        titleContentColor = MaterialTheme.colorScheme.onPrimary,
                        navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                        actionIconContentColor = MaterialTheme.colorScheme.onPrimary
                    )
                )
            },
            bottomBar = {
                if (!showSettings) {
                    NavigationBar {
                        tabs.forEachIndexed { i, (label, icon) ->
                            NavigationBarItem(
                                selected = activeTab == i,
                                onClick = { selectedTab = i },
                                icon = { Icon(icon, contentDescription = label) },
                                label = {
                                    Text(
                                        text = label,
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
            Box(modifier = Modifier.padding(padding)) {
                if (showSettings) {
                    AppSettingsScreen(
                        onSignOut = onSignOut
                    )
                } else {
                    saveableStateHolder.SaveableStateProvider(activeTab) {
                        when (activeTab) {
                            0 -> TeacherHomeScreen(state, viewModel, onSignOut)
                            1 -> TeacherScheduleScreen(state, viewModel)
                            2 -> TeacherClassesScreen(state, viewModel)
                            3 -> TeacherAnalyticsScreen()
                            4 -> TeacherChatScreen(state, viewModel)
                        }
                    }
                }
            }
        }
    }

    if (showNotifications) {
        NotificationsSheet(
            notifications = state.notifications,
            onMarkRead = { viewModel.markNotificationRead(it) },
            onDismiss = { showNotifications = false }
        )
    }
}
