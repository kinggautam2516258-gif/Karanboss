package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.ai.ContactCandidate
import com.example.ai.GojoActionType
import com.example.ai.PendingActionCard
import com.example.ai.PipelineStage
import com.example.ai.YouTubeVideoResult
import com.example.ui.theme.GojoAmberAlert
import com.example.ui.theme.GojoBorderBright
import com.example.ui.theme.GojoCyanGlow
import com.example.ui.theme.GojoElectricBlue
import com.example.ui.theme.GojoSurface
import com.example.ui.theme.GojoSurfaceElevated
import com.example.ui.theme.GojoTextMuted
import com.example.ui.theme.GojoTextPrimary
import com.example.ui.theme.GojoTextSecondary
import com.example.ui.theme.GojoVerifiedEmerald
import com.example.ui.theme.GojoVoidBlack

@Composable
fun CommandPipelineStrip(
    currentStage: PipelineStage,
    modifier: Modifier = Modifier,
) {
    if (currentStage == PipelineStage.IDLE) return

    val stages = listOf(
        PipelineStage.VOICE_INPUT,
        PipelineStage.AI_UNDERSTANDING,
        PipelineStage.INTENT_DETECTION,
        PipelineStage.USER_CONFIRMATION,
        PipelineStage.ACTION_EXECUTION,
        PipelineStage.RESULT_VERIFICATION,
    )

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        items(stages) { stage ->
            val isActive = stage == currentStage
            val isDone = stage.ordinal < currentStage.ordinal
            Surface(
                shape = RoundedCornerShape(50),
                color = when {
                    isActive -> GojoCyanGlow.copy(alpha = 0.22f)
                    isDone -> GojoVerifiedEmerald.copy(alpha = 0.14f)
                    else -> GojoSurface
                },
                border = BorderStroke(
                    width = 1.dp,
                    color = when {
                        isActive -> GojoCyanGlow
                        isDone -> GojoVerifiedEmerald.copy(alpha = 0.6f)
                        else -> GojoBorderBright.copy(alpha = 0.25f)
                    },
                ),
            ) {
                Text(
                    text = stage.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        isActive -> GojoCyanGlow
                        isDone -> GojoVerifiedEmerald
                        else -> GojoTextMuted
                    },
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
    }
}

@Composable
fun PendingActionOverlayCard(
    pending: PendingActionCard,
    onConfirmCall: (PendingActionCard.CallConfirmation) -> Unit,
    onConfirmWhatsApp: (PendingActionCard.WhatsAppConfirmation, String) -> Unit,
    onSelectContact: (ContactCandidate) -> Unit,
    onSubmitManualNumber: (String, String) -> Unit,
    onPlayYouTubeVideo: (YouTubeVideoResult) -> Unit,
    onOpenYouTubeSearchExternal: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = GojoSurfaceElevated),
        border = BorderStroke(1.dp, GojoCyanGlow.copy(alpha = 0.65f)),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            when (pending) {
                is PendingActionCard.CallConfirmation -> {
                    CallConfirmationContent(
                        card = pending,
                        onApprove = { onConfirmCall(pending) },
                        onCancel = onCancel,
                    )
                }

                is PendingActionCard.WhatsAppConfirmation -> {
                    WhatsAppConfirmationContent(
                        card = pending,
                        onApprove = { editedMsg -> onConfirmWhatsApp(pending, editedMsg) },
                        onCancel = onCancel,
                    )
                }

                is PendingActionCard.ContactDisambiguation -> {
                    ContactDisambiguationContent(
                        card = pending,
                        onSelect = onSelectContact,
                        onCancel = onCancel,
                    )
                }

                is PendingActionCard.ManualNumberEntry -> {
                    ManualNumberContent(
                        card = pending,
                        onSubmit = onSubmitManualNumber,
                        onCancel = onCancel,
                    )
                }

                is PendingActionCard.YouTubeResults -> {
                    YouTubeResultsContent(
                        card = pending,
                        onPlayVideo = onPlayYouTubeVideo,
                        onOpenExternal = { onOpenYouTubeSearchExternal(pending.query) },
                        onClose = onCancel,
                    )
                }
            }
        }
    }
}

@Composable
private fun CallConfirmationContent(
    card: PendingActionCard.CallConfirmation,
    onApprove: () -> Unit,
    onCancel: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Default.Call,
            contentDescription = null,
            tint = GojoCyanGlow,
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "CALL APPROVAL REQUIRED",
                style = MaterialTheme.typography.titleSmall,
                color = GojoCyanGlow,
            )
            Text(
                text = "${card.contactName} • ${card.phoneNumber}",
                style = MaterialTheme.typography.titleMedium,
                color = GojoTextPrimary,
            )
        }
    }
    if (card.willUseDialerFallback) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Phone Dialer will open with this number ready for you to tap Call.",
            style = MaterialTheme.typography.bodySmall,
            color = GojoAmberAlert,
        )
    }
    Spacer(modifier = Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(
            onClick = onCancel,
            modifier = Modifier
                .weight(1f)
                .testTag("cancel_action_button"),
            border = BorderStroke(1.dp, GojoBorderBright),
        ) {
            Text("Cancel", color = GojoTextSecondary)
        }
        Button(
            onClick = onApprove,
            modifier = Modifier
                .weight(1f)
                .testTag("approve_call_button"),
            colors = ButtonDefaults.buttonColors(
                containerColor = GojoCyanGlow,
                contentColor = GojoVoidBlack,
            ),
        ) {
            Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Approve & Call", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun WhatsAppConfirmationContent(
    card: PendingActionCard.WhatsAppConfirmation,
    onApprove: (String) -> Unit,
    onCancel: () -> Unit,
) {
    var messageDraft by remember(card.messageBody) { mutableStateOf(card.messageBody) }

    Text(
        text = "WHATSAPP DRAFT PREVIEW",
        style = MaterialTheme.typography.titleSmall,
        color = GojoCyanGlow,
    )
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = "To: ${card.contactName} (${card.phoneNumber.ifBlank { "Pick in WhatsApp" }})",
        style = MaterialTheme.typography.bodyMedium,
        color = GojoTextPrimary,
    )
    Spacer(modifier = Modifier.height(8.dp))
    OutlinedTextField(
        value = messageDraft,
        onValueChange = { messageDraft = it },
        label = { Text("Message") },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("whatsapp_draft_input"),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = GojoCyanGlow,
            unfocusedBorderColor = GojoBorderBright,
            focusedTextColor = GojoTextPrimary,
            unfocusedTextColor = GojoTextPrimary,
        ),
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = "Gojo opens the chat with this draft ready—you press Send inside WhatsApp.",
        style = MaterialTheme.typography.bodySmall,
        color = GojoTextSecondary,
    )
    Spacer(modifier = Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(
            onClick = onCancel,
            modifier = Modifier
                .weight(1f)
                .testTag("cancel_action_button"),
            border = BorderStroke(1.dp, GojoBorderBright),
        ) {
            Text("Cancel", color = GojoTextSecondary)
        }
        Button(
            onClick = { onApprove(messageDraft) },
            modifier = Modifier
                .weight(1f)
                .testTag("approve_whatsapp_button"),
            colors = ButtonDefaults.buttonColors(
                containerColor = GojoVerifiedEmerald,
                contentColor = GojoVoidBlack,
            ),
        ) {
            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Open WhatsApp", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ContactDisambiguationContent(
    card: PendingActionCard.ContactDisambiguation,
    onSelect: (ContactCandidate) -> Unit,
    onCancel: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "SELECT CONTACT (${card.contactQuery.uppercase()})",
            style = MaterialTheme.typography.titleSmall,
            color = GojoCyanGlow,
        )
        IconButton(onClick = onCancel) {
            Icon(Icons.Default.Close, contentDescription = "Close", tint = GojoTextSecondary)
        }
    }
    Spacer(modifier = Modifier.height(6.dp))
    card.candidates.take(4).forEach { candidate ->
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable { onSelect(candidate) },
            color = GojoSurface,
            border = BorderStroke(1.dp, GojoBorderBright.copy(alpha = 0.4f)),
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Person, contentDescription = null, tint = GojoCyanGlow)
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(candidate.displayName, style = MaterialTheme.typography.bodyMedium, color = GojoTextPrimary)
                    Text("${candidate.label} • ${candidate.phoneNumber}", style = MaterialTheme.typography.bodySmall, color = GojoTextSecondary)
                }
                Icon(Icons.Default.CheckCircle, contentDescription = "Select", tint = GojoElectricBlue)
            }
        }
    }
}

@Composable
private fun ManualNumberContent(
    card: PendingActionCard.ManualNumberEntry,
    onSubmit: (String, String) -> Unit,
    onCancel: () -> Unit,
) {
    var phoneInput by remember { mutableStateOf("") }
    var messageInput by remember(card.messageBody) { mutableStateOf(card.messageBody) }

    Text(
        text = if (card.originalAction == GojoActionType.CALL_CONTACT) "ENTER PHONE NUMBER" else "WHATSAPP RECIPIENT",
        style = MaterialTheme.typography.titleSmall,
        color = GojoAmberAlert,
    )
    Spacer(modifier = Modifier.height(4.dp))
    Text(card.reason, style = MaterialTheme.typography.bodySmall, color = GojoTextSecondary)
    Spacer(modifier = Modifier.height(8.dp))
    OutlinedTextField(
        value = phoneInput,
        onValueChange = { phoneInput = it },
        label = { Text("Phone Number (e.g. +9198...)") },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("manual_phone_input"),
    )
    if (card.originalAction == GojoActionType.WHATSAPP_MESSAGE) {
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = messageInput,
            onValueChange = { messageInput = it },
            label = { Text("Message") },
            modifier = Modifier.fillMaxWidth(),
        )
    }
    Spacer(modifier = Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
            Text("Cancel")
        }
        Button(
            onClick = { onSubmit(phoneInput, messageInput) },
            modifier = Modifier.weight(1f),
            enabled = phoneInput.isNotBlank() || card.originalAction == GojoActionType.WHATSAPP_MESSAGE,
        ) {
            Text("Continue")
        }
    }
}

@Composable
private fun YouTubeResultsContent(
    card: PendingActionCard.YouTubeResults,
    onPlayVideo: (YouTubeVideoResult) -> Unit,
    onOpenExternal: () -> Unit,
    onClose: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "YOUTUBE • ${card.query.uppercase()}",
            style = MaterialTheme.typography.titleSmall,
            color = GojoCyanGlow,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onClose) {
            Icon(Icons.Default.Close, contentDescription = "Close", tint = GojoTextSecondary)
        }
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(card.videos, key = { it.videoId }) { video ->
            Surface(
                modifier = Modifier
                    .width(210.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onPlayVideo(video) }
                    .testTag("youtube_video_card"),
                color = GojoSurface,
                border = BorderStroke(1.dp, GojoBorderBright.copy(alpha = 0.45f)),
            ) {
                Column {
                    AsyncImage(
                        model = video.thumbnailUrl,
                        contentDescription = video.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(112.dp),
                    )
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = video.title,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = GojoTextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "${video.channelName} • ${video.durationLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = GojoTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = "Play video",
                                tint = GojoCyanGlow,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
    Spacer(modifier = Modifier.height(10.dp))
    OutlinedButton(
        onClick = onOpenExternal,
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(1.dp, GojoBorderBright),
    ) {
        Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Open Full Search in YouTube")
    }
}
