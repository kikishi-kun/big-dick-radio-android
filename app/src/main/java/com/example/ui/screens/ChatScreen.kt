package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.RecommendationEntity
import com.example.data.RoomUser
import com.example.data.StudioCatalog
import com.example.ui.StudioUiState
import com.example.ui.components.LivePill
import com.example.ui.components.StudioCard
import com.example.ui.components.StudioEmptyState
import com.example.ui.components.UserBadgeAvatar
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonChip
import com.example.ui.theme.CornerBlue
import com.example.ui.theme.CornerRed
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.LiveRed
import com.example.ui.theme.StudioBlue
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ChatScreen(
    state: StudioUiState,
    onSendChat: (String) -> Unit,
    onAddRecommendation: (String) -> Unit,
    onToggleRecommendation: (RecommendationEntity) -> Unit,
    onDeleteRecommendation: (RecommendationEntity) -> Unit,
) {
    var messageDraft by remember { mutableStateOf("") }
    var recDraft by remember { mutableStateOf("") }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("chat_screen"),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Live Chat Panel
        item {
            StudioCard {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LivePill("LIVE CHAT", LiveRed)
                            Text(
                                text = if (state.isIdentityVerified) "as ${state.displayNameOf(state.activeUser)}" else "Syncing profile…",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                    }

                    if (state.chatMessages.isEmpty()) {
                        StudioEmptyState("💬", "No messages yet", "Say hi to the studio below.")
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.chatMessages.takeLast(25).forEach { msg ->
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
                    }

                    // Emoji strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        StudioCatalog.QUICK_EMOJIS.forEach { emoji ->
                            Surface(
                                modifier = Modifier
                                    .clickable { messageDraft += emoji }
                                    .testTag("chat_emoji_$emoji"),
                                shape = RoundedCornerShape(10.dp),
                                color = CarbonChip,
                            ) {
                                Text(emoji, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp))
                            }
                        }
                    }

                    // Composer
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
                            modifier = Modifier
                                .weight(1f)
                                .testTag("chat_input"),
                        )
                        Button(
                            onClick = {
                                if (messageDraft.isNotBlank()) {
                                    onSendChat(messageDraft)
                                    messageDraft = ""
                                }
                            },
                            enabled = messageDraft.isNotBlank(),
                            modifier = Modifier.testTag("chat_send_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        // Recommendations Section
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Recommendations", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                val openCount = state.recommendations.count { !it.isDone }
                Text("$openCount open", style = MaterialTheme.typography.labelLarge, color = StudioBlue)
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = recDraft,
                    onValueChange = { recDraft = it },
                    placeholder = { Text("Add a video, song, or idea…") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("recommendation_input"),
                )
                Button(
                    onClick = {
                        if (recDraft.isNotBlank()) {
                            onAddRecommendation(recDraft)
                            recDraft = ""
                        }
                    },
                    enabled = recDraft.isNotBlank(),
                    modifier = Modifier.testTag("recommendation_add_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add recommendation", modifier = Modifier.size(18.dp))
                }
            }
        }

        if (state.recommendations.isEmpty()) {
            item {
                StudioEmptyState("💡", "No recommendations yet", "Drop things for the other person to check out.")
            }
        } else {
            items(state.recommendations, key = { it.id }) { rec ->
                val isOwner = state.isOwnItem(rec.addedBy)
                val ownerName = state.displayNameOfId(rec.addedBy)
                StudioCard(borderColor = if (rec.isDone) EmeraldLive.copy(alpha = 0.35f) else CarbonBorder) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (isOwner) Modifier.clickable { onToggleRecommendation(rec) } else Modifier)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (isOwner) {
                            IconButton(
                                onClick = { onToggleRecommendation(rec) },
                                modifier = Modifier.testTag("rec_toggle_${rec.id}"),
                            ) {
                                Icon(
                                    imageVector = if (rec.isDone) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = if (rec.isDone) "Mark undone" else "Mark done",
                                    tint = if (rec.isDone) EmeraldLive else TextSecondary,
                                )
                            }
                        } else {
                            Icon(
                                imageVector = if (rec.isDone) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = if (rec.isDone) "Done" else "Open",
                                tint = if (rec.isDone) EmeraldLive.copy(alpha = 0.6f) else TextSecondary,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = rec.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (rec.isDone) TextSecondary else TextPrimary,
                                textDecoration = if (rec.isDone) TextDecoration.LineThrough else TextDecoration.None,
                            )
                            Text(
                                text = "Added by $ownerName${if (isOwner) " (You)" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (rec.isDone) EmeraldLive else TextSecondary,
                            )
                        }
                        if (isOwner) {
                            IconButton(
                                onClick = { onDeleteRecommendation(rec) },
                                modifier = Modifier.testTag("rec_delete_${rec.id}"),
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete recommendation", tint = TextSecondary, modifier = Modifier.size(18.dp))
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = "View only",
                                tint = TextSecondary,
                                modifier = Modifier.padding(end = 12.dp).size(15.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
