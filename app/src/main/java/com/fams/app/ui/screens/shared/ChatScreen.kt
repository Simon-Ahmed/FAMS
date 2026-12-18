package com.fams.app.ui.screens.shared

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fams.app.domain.model.ChatMessage
import com.fams.app.domain.model.ChatDeliveryState
import com.fams.app.domain.model.ChatThread
import com.fams.app.domain.model.User
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

@Composable
fun SharedChatScreen(
    currentUserId: String,
    currentUserName: String,
    chatThreads: List<ChatThread>,
    messages: List<ChatMessage>,
    availableUsers: List<User>,
    onLoadMessages: (otherId: String) -> Unit,
    onSendMessage: (receiverId: String, receiverName: String, text: String) -> Unit,
    onLoadAvailableUsers: () -> Unit
) {
    var selectedThread by remember { mutableStateOf<ChatThread?>(null) }
    var selectedNewUser by remember { mutableStateOf<User?>(null) }
    var messageText by remember { mutableStateOf("") }
    var showUserPicker by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val activeOtherId = when {
        selectedThread != null ->
            selectedThread!!.participantIds.firstOrNull { it != currentUserId }.orEmpty()
        selectedNewUser != null -> selectedNewUser!!.uid
        else -> ""
    }
    val activeOtherName = when {
        selectedThread != null ->
            selectedThread!!.participantNames[activeOtherId].orEmpty().ifBlank { "Unknown user" }
        selectedNewUser != null -> selectedNewUser!!.fullName
        else -> ""
    }
    val inConversation = activeOtherId.isNotBlank()

    BackHandler(enabled = inConversation) {
        selectedThread = null
        selectedNewUser = null
        messageText = ""
    }

    if (!inConversation) {
        ChatInbox(
            chatThreads = chatThreads,
            currentUserId = currentUserId,
            onThreadSelected = { thread ->
                selectedThread = thread
                selectedNewUser = null
                val otherId = thread.participantIds.firstOrNull { it != currentUserId }.orEmpty()
                if (otherId.isNotBlank()) onLoadMessages(otherId)
            },
            onNewConversation = {
                onLoadAvailableUsers()
                showUserPicker = true
            }
        )
    } else {
        ConversationScreen(
            otherName = activeOtherName,
            currentUserId = currentUserId,
            messages = messages,
            messageText = messageText,
            listState = listState,
            onMessageTextChange = { messageText = it },
            onBack = {
                selectedThread = null
                selectedNewUser = null
                messageText = ""
            },
            onSend = {
                val text = messageText.trim()
                if (text.isNotBlank()) {
                    onSendMessage(activeOtherId, activeOtherName, text)
                    messageText = ""
                    onLoadMessages(activeOtherId)
                }
            }
        )
    }

    if (showUserPicker) {
        NewConversationDialog(
            users = availableUsers,
            onDismiss = { showUserPicker = false },
            onUserSelected = { user ->
                selectedNewUser = user
                selectedThread = null
                showUserPicker = false
                onLoadMessages(user.uid)
            }
        )
    }
}

@Composable
private fun ChatInbox(
    chatThreads: List<ChatThread>,
    currentUserId: String,
    onThreadSelected: (ChatThread) -> Unit,
    onNewConversation: () -> Unit
) {
    val sortedThreads = remember(chatThreads) {
        chatThreads.sortedByDescending { it.lastMessageAt }
    }
    var threadQuery by remember { mutableStateOf("") }
    val filteredThreads = remember(sortedThreads, threadQuery, currentUserId) {
        if (threadQuery.isBlank()) sortedThreads
        else sortedThreads.filter { thread ->
            val otherId = thread.participantIds.firstOrNull { it != currentUserId }.orEmpty()
            val otherName = thread.participantNames[otherId].orEmpty()
            otherName.contains(threadQuery, ignoreCase = true) ||
                thread.lastMessage.contains(threadQuery, ignoreCase = true)
        }
    }
    val unreadCount = chatThreads.sumOf { it.unreadCount }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            "Messages",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            if (unreadCount == 0) "Your conversations"
                            else "$unreadCount unread ${if (unreadCount == 1) "message" else "messages"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Icon(
                            Icons.Default.ChatBubble,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }

            if (sortedThreads.isEmpty()) {
                EmptyChatInbox(onNewConversation)
            } else {
                OutlinedTextField(
                    value = threadQuery,
                    onValueChange = { threadQuery = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    placeholder = { Text("Search conversations") },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
                    trailingIcon = {
                        if (threadQuery.isNotBlank()) {
                            IconButton(onClick = { threadQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search")
                            }
                        }
                    }
                )
                if (filteredThreads.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("No matching conversations", style = MaterialTheme.typography.titleSmall)
                            TextButton(onClick = { threadQuery = "" }) {
                                Text("Clear search")
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredThreads, key = { it.id }) { thread ->
                            val otherId = thread.participantIds.firstOrNull { it != currentUserId }.orEmpty()
                            val otherName = thread.participantNames[otherId]
                                .orEmpty()
                                .ifBlank { "Unknown user" }
                            ChatThreadCard(
                                name = otherName,
                                lastMessage = thread.lastMessage,
                                lastMessageAt = thread.lastMessageAt,
                                unreadCount = thread.unreadCount,
                                onClick = { onThreadSelected(thread) }
                            )
                        }
                        item { Spacer(Modifier.height(72.dp)) }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = onNewConversation,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        ) {
            Icon(Icons.Default.Edit, contentDescription = "Start a new conversation")
        }
    }
}

@Composable
private fun ChatThreadCard(
    name: String,
    lastMessage: String,
    lastMessageAt: Long,
    unreadCount: Int,
    onClick: () -> Unit
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            UserAvatar(name = name, size = 48.dp)

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        name,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (unreadCount > 0) FontWeight.Bold else FontWeight.Medium
                    )
                    Text(
                        chatTime(lastMessageAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        lastMessage.ifBlank { "No messages yet" },
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    if (unreadCount > 0) {
                        Spacer(Modifier.width(8.dp))
                        Badge(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ) {
                            Text(unreadCount.toString())
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyChatInbox(onNewConversation: () -> Unit) {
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
                Icons.Default.ChatBubbleOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(72.dp)
                    .padding(18.dp)
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "No conversations yet",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Start a conversation with a teacher, student, or class representative.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(16.dp))
        FilledTonalButton(onClick = onNewConversation) {
            Icon(Icons.Default.Edit, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Start a conversation")
        }
    }
}

@Composable
private fun ConversationScreen(
    otherName: String,
    currentUserId: String,
    messages: List<ChatMessage>,
    messageText: String,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onMessageTextChange: (String) -> Unit,
    onBack: () -> Unit,
    onSend: () -> Unit
) {
    val keyboardController = LocalSoftwareKeyboardController.current

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.primary
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.Default.ArrowBack,
                        contentDescription = "Back to conversations",
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
                UserAvatar(
                    name = otherName,
                    size = 42.dp,
                    containerColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f),
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        otherName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Text(
                        "Conversation",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.76f)
                    )
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f)),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.WavingHand,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            "Start the conversation",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            "Send the first message below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            items(messages, key = { it.id.ifBlank { "${it.senderId}_${it.timestamp}_${it.message}" } }) { message ->
                MessageBubble(
                    message = message,
                    isCurrentUser = message.senderId == currentUserId
                )
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding(),
            tonalElevation = 4.dp,
            shadowElevation = 8.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                OutlinedTextField(
                    value = messageText,
                    onValueChange = onMessageTextChange,
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Type a message") },
                    shape = RoundedCornerShape(20.dp),
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (messageText.trim().isNotBlank()) {
                                onSend()
                                keyboardController?.hide()
                            }
                        }
                    )
                )
                FilledIconButton(
                    onClick = onSend,
                    enabled = messageText.trim().isNotBlank(),
                    modifier = Modifier.size(52.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(Icons.Default.Send, contentDescription = "Send message")
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(message: ChatMessage, isCurrentUser: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isCurrentUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isCurrentUser) 18.dp else 4.dp,
                bottomEnd = if (isCurrentUser) 4.dp else 18.dp
            ),
            color = if (isCurrentUser) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.surface
            },
            tonalElevation = if (isCurrentUser) 0.dp else 2.dp
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 280.dp)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    message.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isCurrentUser) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                Row(
                    modifier = Modifier.align(Alignment.End),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        messageTime(message.timestamp),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isCurrentUser) {
                            MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.72f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    if (isCurrentUser) {
                        MessageDeliveryIndicator(message.deliveryState)
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageDeliveryIndicator(deliveryState: ChatDeliveryState) {
    when (deliveryState) {
        ChatDeliveryState.SENDING -> {
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                strokeWidth = 1.5.dp,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.82f)
            )
        }
        ChatDeliveryState.SENT -> {
            Icon(
                Icons.Default.Check,
                contentDescription = "Sent",
                modifier = Modifier.size(15.dp),
                tint = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.82f)
            )
        }
        ChatDeliveryState.READ -> {
            Row(horizontalArrangement = Arrangement.spacedBy((-5).dp)) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = "Seen",
                    modifier = Modifier.size(15.dp),
                    tint = MaterialTheme.colorScheme.onPrimary
                )
                Icon(
                    Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
        ChatDeliveryState.FAILED -> {
            Icon(
                Icons.Default.ErrorOutline,
                contentDescription = "Failed to send",
                modifier = Modifier.size(15.dp),
                tint = MaterialTheme.colorScheme.errorContainer
            )
        }
    }
}

@Composable
private fun NewConversationDialog(
    users: List<User>,
    onDismiss: () -> Unit,
    onUserSelected: (User) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.PersonAdd, contentDescription = null) },
        title = { Text("New conversation") },
        text = {
            if (users.isEmpty()) {
                Text(
                    "No users are available to message right now.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(users, key = { it.uid }) { user ->
                        ElevatedCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            onClick = { onUserSelected(user) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                UserAvatar(name = user.fullName, size = 42.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        user.fullName.ifBlank { "User" },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        user.role.value.replace("_", " ")
                                            .replaceFirstChar {
                                                if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
                                            },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    Icons.Default.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun UserAvatar(
    name: String,
    size: androidx.compose.ui.unit.Dp,
    containerColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.primary
) {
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
        color = containerColor
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                initials,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = contentColor
            )
        }
    }
}

private fun chatTime(timestamp: Long): String {
    if (timestamp <= 0L) return ""
    val difference = (System.currentTimeMillis() - timestamp).coerceAtLeast(0L)
    val minutes = TimeUnit.MILLISECONDS.toMinutes(difference)
    val hours = TimeUnit.MILLISECONDS.toHours(difference)
    val days = TimeUnit.MILLISECONDS.toDays(difference)

    return when {
        minutes < 1L -> "Now"
        minutes < 60L -> "${minutes}m"
        hours < 24L -> "${hours}h"
        days < 7L -> "${days}d"
        else -> SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(timestamp))
    }
}

private fun messageTime(timestamp: Long): String {
    if (timestamp <= 0L) return ""
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestamp))
}
