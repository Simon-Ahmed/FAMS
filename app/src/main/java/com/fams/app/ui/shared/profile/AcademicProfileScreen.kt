package com.fams.app.ui.shared.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fams.app.domain.model.User
import com.fams.app.ui.components.AccessibilitySettingsCard
import com.fams.app.ui.i18n.LocalAppStrings
import com.fams.app.ui.theme.DbuBlue
import com.fams.app.ui.theme.DbuBlueDark

data class AcademicProfileStat(
    val icon: ImageVector,
    val value: String,
    val label: String
)

@Composable
fun AcademicProfileScreen(
    user: User?,
    roleTitle: String,
    sectionName: String,
    stats: List<AcademicProfileStat>,
    isSaving: Boolean,
    onUpdateProfile: (fullName: String, phone: String) -> Unit,
    onSignOut: () -> Unit,
    onThemeToggle: () -> Unit,
    isDarkTheme: Boolean,
    successMessage: String?,
    errorMessage: String?
) {
    var showEditDialog by rememberSaveable { mutableStateOf(false) }
    var showSignOutDialog by rememberSaveable { mutableStateOf(false) }
    var editSubmitted by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(isSaving, successMessage, errorMessage) {
        when {
            isSaving -> editSubmitted = true
            editSubmitted && errorMessage != null -> editSubmitted = false
            editSubmitted && successMessage == "Profile updated successfully." -> {
                showEditDialog = false
                editSubmitted = false
            }
        }
    }

    val initials = remember(user?.fullName) {
        user?.fullName
            ?.trim()
            ?.split("\\s+".toRegex())
            ?.take(2)
            ?.mapNotNull { it.firstOrNull()?.uppercase() }
            ?.joinToString("")
            ?.ifBlank { roleTitle.first().uppercase() }
            ?: roleTitle.first().uppercase()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(DbuBlueDark, DbuBlue, DbuBlue.copy(alpha = 0.82f))
                        )
                    )
                    .padding(horizontal = 20.dp, vertical = 28.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        modifier = Modifier.size(92.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f),
                        border = BorderStroke(
                            2.dp,
                            MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.72f)
                        )
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = initials,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = user?.fullName?.ifBlank { roleTitle } ?: roleTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = roleTitle,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.86f)
                    )
                    Spacer(Modifier.height(12.dp))
                    AssistChip(
                        onClick = { showEditDialog = true },
                        label = { Text("Edit profile") },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MaterialTheme.colorScheme.onPrimary,
                            labelColor = DbuBlueDark,
                            leadingIconContentColor = DbuBlueDark
                        )
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                stats.forEach { stat ->
                    AcademicProfileStatCard(
                        modifier = Modifier.weight(1f),
                        stat = stat
                    )
                }
            }
        }

        item {
            AcademicProfileSection(
                title = "Personal information",
                subtitle = "Your account details",
                icon = Icons.Default.ContactPage,
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                AcademicProfileRow(
                    Icons.Default.Email,
                    "Email",
                    user?.email.orEmpty().ifBlank { "Not set" }
                )
                AcademicProfileRow(
                    Icons.Default.Phone,
                    "Phone",
                    user?.phone.orEmpty().ifBlank { "Not set" }
                )
                AcademicProfileRow(
                    Icons.Default.Badge,
                    "Student ID",
                    user?.studentId.orEmpty().ifBlank { "Not set" }
                )
                AcademicProfileRow(
                    Icons.Default.Groups,
                    "Section",
                    sectionName.ifBlank { "Not assigned" }
                )
                FilledTonalButton(
                    onClick = { showEditDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Edit profile")
                }
            }
        }

        item {
            val strings = LocalAppStrings.current
            AcademicProfileSection(
                title = "Preferences",
                subtitle = "Customize your app experience",
                icon = Icons.Default.Tune,
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                ListItem(
                    headlineContent = { Text(strings.darkMode) },
                    supportingContent = {
                        Text(if (isDarkTheme) "Dark appearance is active" else "Light appearance is active")
                    },
                    leadingContent = {
                        Icon(
                            if (isDarkTheme) Icons.Default.DarkMode else Icons.Default.LightMode,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    trailingContent = {
                        Switch(checked = isDarkTheme, onCheckedChange = { onThemeToggle() })
                    },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface)
                )
            }
        }

        item {
            AccessibilitySettingsCard(modifier = Modifier.padding(horizontal = 16.dp))
        }

        item {
            val strings = LocalAppStrings.current
            OutlinedButton(
                onClick = { showSignOutDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) {
                Icon(Icons.Default.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(strings.signOut)
            }
        }
    }

    if (showEditDialog) {
        AcademicEditProfileDialog(
            userName = user?.fullName.orEmpty(),
            phone = user?.phone.orEmpty(),
            isSaving = isSaving,
            onDismiss = {
                if (!isSaving) {
                    showEditDialog = false
                    editSubmitted = false
                }
            },
            onSave = onUpdateProfile
        )
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            icon = { Icon(Icons.Default.Logout, contentDescription = null) },
            title = { Text("Sign out?") },
            text = { Text("You will need to sign in again to access your workspace.") },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutDialog = false
                        onSignOut()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Sign out")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun AcademicProfileStatCard(
    modifier: Modifier = Modifier,
    stat: AcademicProfileStat
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(stat.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(
                stat.value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                stat.label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun AcademicProfileSection(
    title: String,
    subtitle: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                Column {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            HorizontalDivider()
            content()
        }
    }
}

@Composable
private fun AcademicProfileRow(icon: ImageVector, label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun AcademicEditProfileDialog(
    userName: String,
    phone: String,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var name by rememberSaveable(userName) { mutableStateOf(userName) }
    var phoneNumber by rememberSaveable(phone) { mutableStateOf(phone) }
    var nameError by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit profile") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        nameError = it.trim().isBlank()
                    },
                    label = { Text("Full name") },
                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                    isError = nameError,
                    supportingText = {
                        if (nameError) Text("Full name is required")
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phoneNumber,
                    onValueChange = { phoneNumber = it },
                    label = { Text("Phone number") },
                    leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.trim().isBlank()) {
                        nameError = true
                    } else {
                        onSave(name, phoneNumber)
                    }
                },
                enabled = !isSaving
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = LocalContentColor.current
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(if (isSaving) "Saving" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text("Cancel")
            }
        }
    )
}
