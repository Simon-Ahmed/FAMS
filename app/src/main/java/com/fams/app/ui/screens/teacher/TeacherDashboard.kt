package com.fams.app.ui.screens.teacher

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
import com.fams.app.domain.model.Announcement
import com.fams.app.domain.model.AnnouncementReply
import com.fams.app.ui.components.NotificationsSheet
import com.fams.app.ui.i18n.LocalAppStrings
import com.fams.app.ui.screens.shared.AnnouncementsScreen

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
    var showProfile by rememberSaveable { mutableStateOf(false) }
    var showNotifications by remember { mutableStateOf(false) }
    val saveableStateHolder = rememberSaveableStateHolder()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.successMessage, state.errorMessage) {
        val msg = state.successMessage ?: state.errorMessage
        if (msg != null) { snackbarHostState.showSnackbar(msg); viewModel.clearMessages() }
    }

    // Handle quick action navigation from Home screen
    LaunchedEffect(state.quickActionTab) {
        state.quickActionTab?.let { tab ->
            showProfile = false
            selectedTab = tab
            viewModel.clearQuickAction()
        }
    }

    val strings = LocalAppStrings.current
    val tabs = listOf(
        strings.home to Icons.Default.Home,
        strings.schedule to Icons.Default.CalendarMonth,
        strings.classes to Icons.Default.School,
        "Analytics" to Icons.Default.BarChart,
        "Announcements" to Icons.Default.Campaign,
        strings.chat to Icons.Default.Chat
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (showProfile) strings.profile else tabs[selectedTab].first) },
                navigationIcon = {
                    if (showProfile) {
                        IconButton(onClick = { showProfile = false }) {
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
                    IconButton(onClick = { showProfile = !showProfile }) {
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
            if (!showProfile) {
                NavigationBar {
                    tabs.forEachIndexed { i, (label, icon) ->
                        NavigationBarItem(
                            selected = selectedTab == i,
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
            if (showProfile) {
                TeacherProfileScreen(
                    state = state,
                    onUpdateProfile = viewModel::updateProfile,
                    onSignOut = onSignOut,
                    onThemeToggle = onThemeToggle,
                    isDarkTheme = isDarkTheme
                )
            } else {
                saveableStateHolder.SaveableStateProvider(selectedTab) {
                    when (selectedTab) {
                        0 -> TeacherHomeScreen(state, viewModel, onSignOut)
                        1 -> TeacherScheduleScreen(state, viewModel)
                        2 -> TeacherClassesScreen(state, viewModel)
                        3 -> TeacherAnalyticsScreen()
                        4 -> AnnouncementsScreen(
                            announcements = state.announcements,
                            currentUserId = state.currentUser?.uid ?: "",
                            currentUserName = state.currentUser?.fullName ?: "",
                            canPost = true,
                            targetRole = "student",
                            onPost = { title, body ->
                                viewModel.postAnnouncement(
                                    Announcement(
                                        title = title,
                                        body = body,
                                        authorId = state.currentUser?.uid ?: "",
                                        authorName = state.currentUser?.fullName ?: "",
                                        targetRole = "student"
                                    )
                                )
                            },
                            onReply = { annId, msg ->
                                viewModel.replyToAnnouncement(
                                    annId,
                                    AnnouncementReply(
                                        authorId = state.currentUser?.uid ?: "",
                                        authorName = state.currentUser?.fullName ?: "",
                                        message = msg
                                    )
                                )
                            }
                        )
                        5 -> TeacherChatScreen(state, viewModel)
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
