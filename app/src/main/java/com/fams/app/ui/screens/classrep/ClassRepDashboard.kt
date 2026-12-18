package com.fams.app.ui.screens.classrep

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
import com.fams.app.domain.model.Announcement
import com.fams.app.domain.model.AnnouncementReply
import com.fams.app.ui.components.NotificationsSheet
import com.fams.app.ui.i18n.LocalAppStrings
import com.fams.app.ui.screens.shared.AnnouncementsScreen
import com.fams.app.ui.screens.student.QuizTakingScreen
import com.fams.app.ui.shared.profile.AppSettingsScreen
import com.fams.app.ui.shared.profile.AcademicProfileScreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClassRepDashboard(
    isDarkTheme: Boolean,
    onThemeToggle: () -> Unit,
    onSignOut: () -> Unit,
    viewModel: ClassRepViewModel = viewModel(factory = ClassRepViewModel.Factory)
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
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessages()
        }
    }

    // Handle Quiz Overlay
    if (state.activeQuiz != null) {
        QuizTakingScreen(
            quiz = state.activeQuiz!!,
            onSubmit = { answers -> viewModel.submitQuiz(answers) },
            quizSessions = emptyList(),
            currentUserId = state.currentUser?.uid ?: ""
        )
        return
    }

    val strings = LocalAppStrings.current
    BackHandler(enabled = showSettings) { showSettings = false }

    val tabs = listOf(
        strings.home to Icons.Default.Home,
        strings.schedule to Icons.Default.CalendarMonth,
        strings.courses to Icons.Default.MenuBook,
        strings.chat to Icons.Default.Forum
    )

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                AcademicProfileScreen(
                    user = state.currentUser,
                    roleTitle = "Class Representative",
                    sectionName = state.sectionName,
                    sectionNameError = state.sectionNameError,
                    streamName = state.streamName,
                    streamNameError = state.streamNameError,
                    isSaving = state.isProfileSaving,
                    onUpdateProfile = viewModel::updateProfile,
                    onOpenSettings = {
                        scope.launch {
                            drawerState.close()
                            showSettings = true
                        }
                    },
                    successMessage = state.successMessage,
                    errorMessage = state.errorMessage
                )
            }
        }
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(if (showSettings) strings.settings else tabs[selectedTab].first) },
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
                if (showSettings) {
                    AppSettingsScreen(
                        onSignOut = onSignOut
                    )
                } else {
                    saveableStateHolder.SaveableStateProvider(selectedTab) {
                        when (selectedTab) {
                            0 -> ClassRepHomeScreen(
                                state = state,
                                viewModel = viewModel,
                                onNavigateToTab = { selectedTab = it }
                            )
                            1 -> ClassRepScheduleScreen(state)
                            2 -> ClassRepCoursesScreen(state, viewModel)
                            3 -> ClassRepCommsScreen(state, viewModel)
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

@Composable
private fun ClassRepCommsScreen(state: ClassRepUiState, viewModel: ClassRepViewModel) {
    var subTab by rememberSaveable { mutableIntStateOf(0) }
    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = subTab) {
            Tab(selected = subTab == 0, onClick = { subTab = 0 }, text = { Text("Announcements") })
            Tab(selected = subTab == 1, onClick = { subTab = 1 }, text = { Text("Chat") })
        }
        when (subTab) {
            0 -> AnnouncementsScreen(
                announcements = state.announcements,
                currentUserId = state.currentUser?.uid ?: "",
                currentUserName = state.currentUser?.fullName ?: "",
                canPost = true,
                targetRole = state.currentUser?.sectionId ?: "student",
                onPost = { title, body ->
                    viewModel.postAnnouncement(
                        Announcement(
                            title = title,
                            body = body,
                            authorId = state.currentUser?.uid ?: "",
                            authorName = state.currentUser?.fullName ?: "",
                            targetRole = state.currentUser?.sectionId ?: "student"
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
            1 -> ClassRepChatScreen(state, viewModel)
        }
    }
}
