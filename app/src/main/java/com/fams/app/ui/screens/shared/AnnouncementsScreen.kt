package com.fams.app.ui.screens.shared

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fams.app.domain.model.Announcement
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class AnnouncementSectionOption(val id: String, val name: String)

@Composable
fun AnnouncementsScreen(
    announcements: List<Announcement>,
    currentUserId: String,
    currentUserName: String,
    canPost: Boolean,
    targetRole: String,
    onPost: (title: String, body: String) -> Unit,
    onReply: (announcementId: String, message: String) -> Unit,
    sectionOptions: List<AnnouncementSectionOption> = emptyList(),
    initialSectionIds: Set<String> = emptySet(),
    onPostToSections: ((title: String, body: String, sectionIds: List<String>) -> Unit)? = null
) {
    var showPostDialog by remember { mutableStateOf(false) }
    var expandedId by remember { mutableStateOf<String?>(null) }
    var replyingToId by remember { mutableStateOf<String?>(null) }
    val sortedAnnouncements = remember(announcements) {
        announcements.sortedByDescending { it.createdAt }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            AnnouncementHeader(
                announcementCount = announcements.size,
                targetRole = targetRole,
                canPost = canPost
            )

            if (sortedAnnouncements.isEmpty()) {
                EmptyAnnouncements(
                    canPost = canPost,
                    onPost = { showPostDialog = true }
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 12.dp,
                        bottom = 88.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(sortedAnnouncements, key = { it.id }) { announcement ->
                        AnnouncementCard(
                            announcement = announcement,
                            expanded = expandedId == announcement.id,
                            onExpand = {
                                expandedId = if (expandedId == announcement.id) null else announcement.id
                            },
                            onReply = { replyingToId = announcement.id }
                        )
                    }
                }
            }
        }

        if (canPost) {
            ExtendedFloatingActionButton(
                onClick = { showPostDialog = true },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp),
                icon = {
                    Icon(Icons.Default.Add, contentDescription = null)
                },
                text = { Text("Post") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        }
    }

    if (showPostDialog) {
        PostAnnouncementDialog(
            targetRole = targetRole,
            sectionOptions = sectionOptions,
            initialSectionIds = initialSectionIds,
            onDismiss = { showPostDialog = false },
            onConfirm = { title, body, sectionIds ->
                if (onPostToSections != null) {
                    onPostToSections(title, body, sectionIds)
                } else {
                    onPost(title, body)
                }
                showPostDialog = false
            }
        )
    }

    replyingToId?.let { announcementId ->
        ReplyDialog(
            onDismiss = { replyingToId = null },
            onConfirm = { message ->
                onReply(announcementId, message)
                replyingToId = null
            }
        )
    }
}

@Composable
private fun AnnouncementHeader(
    announcementCount: Int,
    targetRole: String,
    canPost: Boolean
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primary
            ) {
                Icon(
                    Icons.Default.Campaign,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(11.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Announcements",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "$announcementCount ${if (announcementCount == 1) "update" else "updates"} · ${
                        audienceLabel(targetRole)
                    }",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (canPost) {
                AssistChip(
                    onClick = {},
                    label = { Text("You can post") },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        labelColor = MaterialTheme.colorScheme.primary,
                        leadingIconContentColor = MaterialTheme.colorScheme.primary
                    )
                )
            }
        }
    }
}

@Composable
private fun AnnouncementCard(
    announcement: Announcement,
    expanded: Boolean,
    onExpand: () -> Unit,
    onReply: () -> Unit
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                AuthorAvatar(name = announcement.authorName)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        announcement.title.ifBlank { "Announcement" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            announcement.authorName.ifBlank { "Unknown author" },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            "•",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            announcementTime(announcement.createdAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onExpand) {
                    Icon(
                        if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "Collapse announcement" else "Expand announcement"
                    )
                }
            }

            Text(
                announcement.body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = if (expanded) Int.MAX_VALUE else 3
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Groups,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            audienceLabel(announcement.targetRole),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                if (announcement.replies.isNotEmpty()) {
                    Text(
                        "${announcement.replies.size} ${
                            if (announcement.replies.size == 1) "reply" else "replies"
                        }",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (expanded) {
                HorizontalDivider()

                if (announcement.replies.isNotEmpty()) {
                    Text(
                        "Conversation",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    announcement.replies.sortedBy { it.timestamp }.forEach { reply ->
                        ReplyCard(replyAuthor = reply.authorName, replyMessage = reply.message, replyAt = reply.timestamp)
                    }
                } else {
                    Text(
                        "No replies yet. Start the conversation.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedButton(
                    onClick = onReply,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        Icons.Default.Reply,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Reply")
                }
            }
        }
    }
}

@Composable
private fun ReplyCard(replyAuthor: String, replyMessage: String, replyAt: Long) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            AuthorAvatar(name = replyAuthor, size = 32.dp)
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        replyAuthor.ifBlank { "User" },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        announcementTime(replyAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    replyMessage,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun AuthorAvatar(name: String, size: androidx.compose.ui.unit.Dp = 40.dp) {
    val initials = remember(name) {
        name.trim()
            .split("\\s+".toRegex())
            .take(2)
            .mapNotNull { it.firstOrNull()?.uppercase() }
            .joinToString("")
            .ifBlank { "U" }
    }

    Surface(
        modifier = Modifier.size(size),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                initials,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun EmptyAnnouncements(canPost: Boolean, onPost: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Icon(
                Icons.Default.Campaign,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(72.dp)
                    .padding(18.dp)
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "No announcements yet",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            if (canPost) "Share an update with your audience." else "New updates will appear here.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (canPost) {
            Spacer(Modifier.height(16.dp))
            FilledTonalButton(onClick = onPost) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Post announcement")
            }
        }
    }
}

@Composable
private fun PostAnnouncementDialog(
    targetRole: String,
    sectionOptions: List<AnnouncementSectionOption>,
    initialSectionIds: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: (String, String, List<String>) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var attemptedSubmit by remember { mutableStateOf(false) }
    var selectedSectionIds by remember(sectionOptions, initialSectionIds) {
        mutableStateOf(initialSectionIds.filter { id -> sectionOptions.any { it.id == id } }.toSet())
    }
    val titleError = attemptedSubmit && title.trim().isBlank()
    val bodyError = attemptedSubmit && body.trim().isBlank()
    val sectionError = attemptedSubmit && sectionOptions.isNotEmpty() && selectedSectionIds.isEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Campaign, contentDescription = null) },
        title = { Text("Post announcement") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (sectionOptions.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Groups,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                "Audience: ${audienceLabel(targetRole)}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                } else {
                    Text(
                        "Select one or more sections",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        sectionOptions.forEach { section ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = section.id in selectedSectionIds,
                                    onCheckedChange = { checked ->
                                        selectedSectionIds = if (checked) {
                                            selectedSectionIds + section.id
                                        } else {
                                            selectedSectionIds - section.id
                                        }
                                    }
                                )
                                Text(
                                    section.name,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                    if (sectionError) {
                        Text(
                            "Select at least one section",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    isError = titleError,
                    supportingText = {
                        if (titleError) Text("Add a title")
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text("Message") },
                    isError = bodyError,
                    supportingText = {
                        if (bodyError) Text("Add a message")
                    },
                    minLines = 4,
                    maxLines = 7,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    attemptedSubmit = true
                    if (title.trim().isNotBlank() && body.trim().isNotBlank() &&
                        (sectionOptions.isEmpty() || selectedSectionIds.isNotEmpty())
                    ) {
                        onConfirm(title.trim(), body.trim(), selectedSectionIds.toList())
                    }
                }
            ) {
                Icon(Icons.Default.Send, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Post")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun ReplyDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var message by remember { mutableStateOf("") }
    var attemptedSubmit by remember { mutableStateOf(false) }
    val messageError = attemptedSubmit && message.trim().isBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Reply, contentDescription = null) },
        title = { Text("Add reply") },
        text = {
            OutlinedTextField(
                value = message,
                onValueChange = { message = it },
                label = { Text("Your reply") },
                isError = messageError,
                supportingText = {
                    if (messageError) Text("Write a reply")
                },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    attemptedSubmit = true
                    if (message.trim().isNotBlank()) onConfirm(message.trim())
                }
            ) {
                Icon(Icons.Default.Send, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Send")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

private fun audienceLabel(targetRole: String): String =
    when (targetRole.lowercase(Locale.getDefault())) {
        "all" -> "Everyone"
        "student" -> "Students"
        "teacher" -> "Teachers"
        "class_rep" -> "Class representatives"
        "sections" -> "Selected sections"
        else -> targetRole.ifBlank { "Everyone" }
    }

private fun announcementTime(timestamp: Long): String {
    if (timestamp <= 0L) return "Recently"
    val difference = (System.currentTimeMillis() - timestamp).coerceAtLeast(0L)
    val minutes = TimeUnit.MILLISECONDS.toMinutes(difference)
    val hours = TimeUnit.MILLISECONDS.toHours(difference)
    val days = TimeUnit.MILLISECONDS.toDays(difference)

    return when {
        minutes < 1L -> "Just now"
        minutes < 60L -> "$minutes min ago"
        hours < 24L -> "$hours hr ago"
        days < 7L -> "$days d ago"
        else -> SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(timestamp))
    }
}
