package com.fams.app.ui.screens.student

import androidx.compose.runtime.*
import com.fams.app.ui.screens.shared.SharedChatScreen

@Composable
fun StudentChatScreen(state: StudentUiState, viewModel: StudentViewModel) {
    SharedChatScreen(
        currentUserId = state.currentUser?.uid ?: "",
        currentUserName = state.currentUser?.fullName ?: "",
        chatThreads = state.chatThreads,
        messages = state.messages,
        availableUsers = state.availableUsers,
        onLoadMessages = { otherId -> viewModel.loadMessages(otherId) },
        onSendMessage = { receiverId, receiverName, text ->
            viewModel.sendMessage(receiverId, receiverName, text)
        },
        onLoadAvailableUsers = { viewModel.loadAvailableUsers() }
    )
}
