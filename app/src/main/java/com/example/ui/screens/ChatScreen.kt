package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.RoomUser
import com.example.data.StudioCatalog
import com.example.ui.StudioUiState
import com.example.ui.components.LivePill
import com.example.ui.components.StudioCard
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.UserBadgeAvatar
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonChip
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CornerBlue
import com.example.ui.theme.CornerRed
import com.example.ui.theme.LiveRed
import com.example.ui.theme.StudioBlue
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ChatScreen(
    state: StudioUiState,
    onSendChat: (String) -> Unit,
) {
    var messageDraft by remember { mutableStateOf("") }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val messages = state.chatMessages
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    var hasScrolledInitially by remember { mutableStateOf(false) }
    var lastViewportHeight by remember { mutableIntStateOf(0) }

    val isNearBottom by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount == 0 || lastVisible >= info.totalItemsCount - 2
        }
    }

    val sendCurrentDraft = {
        if (messageDraft.isNotBlank()) {
            onSendChat(messageDraft)
            messageDraft = ""
        }
    }

    LaunchedEffect(messages.size, messages.lastOrNull()?.id) {
        if (messages.isNotEmpty()) {
            if (!hasScrolledInitially) {
                listState.scrollToItem(messages.lastIndex)
                hasScrolledInitially = true
            } else {
                listState.animateScrollToItem(messages.lastIndex)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("chat_screen"),
    ) {
        StudioCard(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        LivePill("LIVE CHAT", LiveRed)
                        Text(
                            text = if (state.isIdentityVerified) "as ${state.displayNameOf(state.activeUser)}" else "Syncing profile…",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                    if (messages.isNotEmpty()) {
                        Text(
                            text = "${messages.size} msg${if (messages.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
                    }
                }

                HorizontalDivider(color = CarbonBorder.copy(alpha = 0.7f))

                // Scrollable messages list filling remaining space
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .onSizeChanged { size ->
                            val prev = lastViewportHeight
                            lastViewportHeight = size.height
                            if (prev > 0 && size.height < prev && messages.isNotEmpty() && isNearBottom) {
                                coroutineScope.launch {
                                    listState.scrollToItem(messages.lastIndex)
                                }
                            }
                        },
                ) {
                    if (messages.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            StudioEmptyState("💬", "No messages yet", "Say hi to the studio below.")
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("chat_messages_list"),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom),
                        ) {
                            items(messages, key = { it.id }) { msg ->
                                val sender = RoomUser.entries.find { it.id == msg.sender }
                                val isMine = state.isOwnItem(msg.sender)
                                val senderName = state.displayNameOfId(msg.sender)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    if (!isMine && sender != null) {
                                        UserBadgeAvatar(sender, size = 30.dp)
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (isMine) StudioBlue.copy(alpha = 0.2f) else CarbonChip,
                                        border = BorderStroke(
                                            1.dp,
                                            when (sender) {
                                                RoomUser.RAFAEL -> CornerBlue.copy(alpha = 0.4f)
                                                RoomUser.TEXAS -> CornerRed.copy(alpha = 0.4f)
                                                null -> CarbonBorder
                                            },
                                        ),
                                        modifier = Modifier.fillMaxWidth(0.82f),
                                    ) {
                                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Text(
                                                    senderName,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = when (sender) {
                                                        RoomUser.RAFAEL -> CornerBlue
                                                        RoomUser.TEXAS -> CornerRed
                                                        null -> TextSecondary
                                                    },
                                                )
                                                Text(
                                                    timeFmt.format(Date(msg.createdAt)),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = TextSecondary,
                                                )
                                            }
                                            Spacer(Modifier.height(2.dp))
                                            Text(msg.body, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                                        }
                                    }
                                }
                            }
                        }

                        androidx.compose.animation.AnimatedVisibility(
                            visible = !isNearBottom,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(10.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = CarbonElevated,
                                border = BorderStroke(1.dp, StudioBlue.copy(alpha = 0.55f)),
                                shadowElevation = 4.dp,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable {
                                        coroutineScope.launch {
                                            listState.animateScrollToItem(messages.lastIndex)
                                        }
                                    }
                                    .testTag("chat_scroll_bottom_button"),
                            ) {
                                Box(
                                    modifier = Modifier.size(36.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "Scroll to latest message",
                                        tint = StudioBlue,
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = CarbonBorder.copy(alpha = 0.7f))

                // Pinned emoji strip & composer
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        StudioCatalog.QUICK_EMOJIS.forEach { emoji ->
                            Surface(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable { messageDraft += emoji }
                                    .testTag("chat_emoji_$emoji"),
                                shape = RoundedCornerShape(10.dp),
                                color = CarbonChip,
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                ) {
                                    Text(emoji, fontSize = 18.sp)
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = messageDraft,
                            onValueChange = { messageDraft = it },
                            placeholder = { Text("Write a room message…") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { sendCurrentDraft() }),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("chat_input"),
                        )
                        Button(
                            onClick = sendCurrentDraft,
                            enabled = messageDraft.isNotBlank(),
                            modifier = Modifier.testTag("chat_send_button"),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
