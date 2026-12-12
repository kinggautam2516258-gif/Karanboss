package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.BatteryTelemetry
import com.example.ai.ChatMessage
import com.example.ai.ContactCandidate
import com.example.ai.CoreAnimState
import com.example.ai.PendingActionCard
import com.example.ai.PipelineStage
import com.example.ai.YouTubeVideoResult
import com.example.data.GojoSettings
import com.example.ui.components.CommandPipelineStrip
import com.example.ui.components.HolographicCore
import com.example.ui.components.PendingActionOverlayCard
import com.example.ui.theme.GojoAmberAlert
import com.example.ui.theme.GojoBorderBright
import com.example.ui.theme.GojoBorderSubtle
import com.example.ui.theme.GojoCrimsonError
import com.example.ui.theme.GojoCyanGlow
import com.example.ui.theme.GojoDeepAzure
import com.example.ui.theme.GojoElectricBlue
import com.example.ui.theme.GojoObsidian
import com.example.ui.theme.GojoSurface
import com.example.ui.theme.GojoSurfaceElevated
import com.example.ui.theme.GojoTextMuted
import com.example.ui.theme.GojoTextPrimary
import com.example.ui.theme.GojoTextSecondary
import com.example.ui.theme.GojoVerifiedEmerald
import com.example.ui.theme.GojoVoidBlack
import com.example.voice.ListeningMode

private val QUICK_PROMPTS = listOf(
    "YouTube pe MrBeast search karo",
    "Battery status check karo",
    "Date aur time batao",
    "Set alarm 7:00 AM",
    "Good morning Gojo",
    "Open Chrome",
)

@Composable
fun GojoHomeScreen(
    messages: List<ChatMessage>,
    coreState: CoreAnimState,
    listeningMode: ListeningMode,
    pipelineStage: PipelineStage,
    audioLevel: Float,
    partialTranscript: String,
    settings: GojoSettings,
    batteryTelemetry: BatteryTelemetry,
    pendingAction: PendingActionCard?,
    statusBanner: String?,
    isThinking: Boolean,
    onCoreTap: () -> Unit,
    onToggleWakeStandby: () -> Unit,
    onSendCommand: (String) -> Unit,
    onConfirmCall: (PendingActionCard.CallConfirmation) -> Unit,
    onConfirmWhatsApp: (PendingActionCard.WhatsAppConfirmation, String) -> Unit,
    onSelectContact: (ContactCandidate) -> Unit,
    onSubmitManualNumber: (String, String) -> Unit,
    onPlayYouTubeVideo: (YouTubeVideoResult) -> Unit,
    onOpenYouTubeSearchExternal: (String) -> Unit,
    onCancelPending: () -> Unit,
    onDismissBanner: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMemory: () -> Unit,
) {
    var inputText by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Scaffold(
        containerColor = GojoVoidBlack,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { _ ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(GojoVoidBlack)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                GojoElectricBlue.copy(alpha = 0.16f),
                                GojoCyanGlow.copy(alpha = 0.05f),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 0.5f, size.height * 0.18f),
                            radius = size.maxDimension * 0.55f,
                        ),
                    )
                }
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top),
                ),
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isWideScreen = maxWidth >= 720.dp

                Column(modifier = Modifier.fillMaxSize()) {
                    GojoTopHudBar(
                        settings = settings,
                        batteryTelemetry = batteryTelemetry,
                        listeningMode = listeningMode,
                        onToggleWakeStandby = onToggleWakeStandby,
                        onOpenMemory = onOpenMemory,
                        onOpenSettings = onOpenSettings,
                    )

                    if (isWideScreen) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .width(320.dp)
                                    .fillMaxHeight()
                                    .padding(vertical = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                HolographicCore(
                                    coreState = coreState,
                                    audioLevel = audioLevel,
                                    partialTranscript = partialTranscript,
                                    onCoreTap = onCoreTap,
                                    coreDiameter = 210.dp,
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                CommandPipelineStrip(currentStage = pipelineStage)
                            }

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                            ) {
                                AssistantConversationArea(
                                    messages = messages,
                                    listState = listState,
                                    pendingAction = pendingAction,
                                    statusBanner = statusBanner,
                                    onConfirmCall = onConfirmCall,
                                    onConfirmWhatsApp = onConfirmWhatsApp,
                                    onSelectContact = onSelectContact,
                                    onSubmitManualNumber = onSubmitManualNumber,
                                    onPlayYouTubeVideo = onPlayYouTubeVideo,
                                    onOpenYouTubeSearchExternal = onOpenYouTubeSearchExternal,
                                    onCancelPending = onCancelPending,
                                    onDismissBanner = onDismissBanner,
                                    onQuickPrompt = onSendCommand,
                                    modifier = Modifier.weight(1f),
                                )
                                CommandInputDock(
                                    inputText = inputText,
                                    onInputChange = { inputText = it },
                                    coreState = coreState,
                                    isThinking = isThinking,
                                    onMicTap = onCoreTap,
                                    onSend = {
                                        if (inputText.isNotBlank()) {
                                            onSendCommand(inputText)
                                            inputText = ""
                                        }
                                    },
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Spacer(modifier = Modifier.height(6.dp))
                            HolographicCore(
                                coreState = coreState,
                                audioLevel = audioLevel,
                                partialTranscript = partialTranscript,
                                onCoreTap = onCoreTap,
                                coreDiameter = 154.dp,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            CommandPipelineStrip(currentStage = pipelineStage)
                            Spacer(modifier = Modifier.height(6.dp))

                            AssistantConversationArea(
                                messages = messages,
                                listState = listState,
                                pendingAction = pendingAction,
                                statusBanner = statusBanner,
                                onConfirmCall = onConfirmCall,
                                onConfirmWhatsApp = onConfirmWhatsApp,
                                onSelectContact = onSelectContact,
                                onSubmitManualNumber = onSubmitManualNumber,
                                onPlayYouTubeVideo = onPlayYouTubeVideo,
                                onOpenYouTubeSearchExternal = onOpenYouTubeSearchExternal,
                                onCancelPending = onCancelPending,
                                onDismissBanner = onDismissBanner,
                                onQuickPrompt = onSendCommand,
                                modifier = Modifier
                                    .weight(1f)
                                    .widthIn(max = 640.dp),
                            )

                            CommandInputDock(
                                inputText = inputText,
                                onInputChange = { inputText = it },
                                coreState = coreState,
                                isThinking = isThinking,
                                onMicTap = onCoreTap,
                                onSend = {
                                    if (inputText.isNotBlank()) {
                                        onSendCommand(inputText)
                                        inputText = ""
                                    }
                                },
                                modifier = Modifier.widthIn(max = 640.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GojoTopHudBar(
    settings: GojoSettings,
    batteryTelemetry: BatteryTelemetry,
    listeningMode: ListeningMode,
    onToggleWakeStandby: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val grokConfigured = settings.grokBackendUrl.isNotBlank()
    val providerChipText = when {
        grokConfigured -> "GROK (${settings.grokModelName})"
        else -> settings.aiProviderMode.shortTag
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "GOJO AI",
                    style = MaterialTheme.typography.headlineSmall,
                    color = GojoTextPrimary,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = GojoDeepAzure.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, GojoCyanGlow.copy(alpha = 0.55f)),
                ) {
                    Text(
                        text = providerChipText,
                        style = MaterialTheme.typography.labelSmall,
                        color = GojoCyanGlow,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (batteryTelemetry.isCharging) {
                            Icons.Default.BatteryChargingFull
                        } else {
                            Icons.Default.BatteryStd
                        },
                        contentDescription = "Battery ${batteryTelemetry.percentage}%",
                        tint = GojoVerifiedEmerald,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "${batteryTelemetry.percentage}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = GojoTextSecondary,
                    )
                }

                Surface(
                    modifier = Modifier
                        .clickable(onClick = onToggleWakeStandby)
                        .testTag("wake_standby_chip"),
                    shape = RoundedCornerShape(50),
                    color = if (listeningMode == ListeningMode.WAKE_STANDBY) {
                        GojoCyanGlow.copy(alpha = 0.18f)
                    } else {
                        GojoSurface
                    },
                    border = BorderStroke(
                        1.dp,
                        if (listeningMode == ListeningMode.WAKE_STANDBY) {
                            GojoCyanGlow
                        } else {
                            GojoBorderSubtle
                        },
                    ),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = null,
                            tint = if (listeningMode == ListeningMode.WAKE_STANDBY) GojoCyanGlow else GojoTextMuted,
                            modifier = Modifier.size(12.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (listeningMode == ListeningMode.WAKE_STANDBY) "HEY GOJO ON" else "WAKE STANDBY",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (listeningMode == ListeningMode.WAKE_STANDBY) GojoCyanGlow else GojoTextMuted,
                        )
                    }
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onOpenMemory,
                modifier = Modifier.testTag("memory_nav_button"),
            ) {
                Icon(
                    imageVector = Icons.Default.History,
                    contentDescription = stringResource(R.string.memory_cd),
                    tint = GojoTextSecondary,
                )
            }
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.testTag("settings_nav_button"),
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = stringResource(R.string.settings_cd),
                    tint = GojoCyanGlow,
                )
            }
        }
    }
}

@Composable
private fun AssistantConversationArea(
    messages: List<ChatMessage>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    pendingAction: PendingActionCard?,
    statusBanner: String?,
    onConfirmCall: (PendingActionCard.CallConfirmation) -> Unit,
    onConfirmWhatsApp: (PendingActionCard.WhatsAppConfirmation, String) -> Unit,
    onSelectContact: (ContactCandidate) -> Unit,
    onSubmitManualNumber: (String, String) -> Unit,
    onPlayYouTubeVideo: (YouTubeVideoResult) -> Unit,
    onOpenYouTubeSearchExternal: (String) -> Unit,
    onCancelPending: () -> Unit,
    onDismissBanner: () -> Unit,
    onQuickPrompt: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        AnimatedVisibility(visible = statusBanner != null) {
            if (statusBanner != null) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .clickable { onDismissBanner() },
                    shape = RoundedCornerShape(12.dp),
                    color = GojoSurfaceElevated,
                    border = BorderStroke(1.dp, GojoAmberAlert.copy(alpha = 0.6f)),
                ) {
                    Text(
                        text = statusBanner,
                        style = MaterialTheme.typography.bodySmall,
                        color = GojoAmberAlert,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }

        AnimatedVisibility(visible = pendingAction != null) {
            if (pendingAction != null) {
                PendingActionOverlayCard(
                    pending = pendingAction,
                    onConfirmCall = onConfirmCall,
                    onConfirmWhatsApp = onConfirmWhatsApp,
                    onSelectContact = onSelectContact,
                    onSubmitManualNumber = onSubmitManualNumber,
                    onPlayYouTubeVideo = onPlayYouTubeVideo,
                    onOpenYouTubeSearchExternal = onOpenYouTubeSearchExternal,
                    onCancel = onCancelPending,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(messages, key = { it.id }) { msg ->
                ChatMessageBubble(msg)
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(QUICK_PROMPTS) { prompt ->
                Surface(
                    modifier = Modifier.clickable { onQuickPrompt(prompt) },
                    shape = RoundedCornerShape(50),
                    color = GojoSurface,
                    border = BorderStroke(1.dp, GojoBorderSubtle),
                ) {
                    Text(
                        text = prompt,
                        style = MaterialTheme.typography.bodySmall,
                        color = GojoTextSecondary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(msg: ChatMessage) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 330.dp),
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (msg.isUser) 18.dp else 4.dp,
                bottomEnd = if (msg.isUser) 4.dp else 18.dp,
            ),
            color = when {
                msg.isError -> GojoCrimsonError.copy(alpha = 0.16f)
                msg.isUser -> GojoDeepAzure.copy(alpha = 0.72f)
                else -> GojoObsidian
            },
            border = BorderStroke(
                width = 1.dp,
                color = when {
                    msg.isError -> GojoCrimsonError.copy(alpha = 0.65f)
                    msg.isUser -> GojoElectricBlue.copy(alpha = 0.7f)
                    else -> GojoBorderSubtle
                },
            ),
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (!msg.isUser && !msg.providerTag.isNullOrBlank()) {
                    Text(
                        text = "GOJO • ${msg.providerTag}",
                        style = MaterialTheme.typography.labelSmall,
                        color = GojoCyanGlow,
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                }

                Text(
                    text = msg.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = GojoTextPrimary,
                )

                if (msg.planSteps.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(GojoSurface, RoundedCornerShape(10.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = "TASK PLAN",
                            style = MaterialTheme.typography.labelSmall,
                            color = GojoCyanGlow,
                        )
                        msg.planSteps.forEachIndexed { idx, step ->
                            Text(
                                text = "${idx + 1}. $step",
                                style = MaterialTheme.typography.bodySmall,
                                color = GojoTextSecondary,
                            )
                        }
                    }
                }

                if (!msg.verificationBadge.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    val ok = msg.isVerifiedSuccess == true
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (ok) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = if (ok) GojoVerifiedEmerald else GojoAmberAlert,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = msg.verificationBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (ok) GojoVerifiedEmerald else GojoAmberAlert,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CommandInputDock(
    inputText: String,
    onInputChange: (String) -> Unit,
    coreState: CoreAnimState,
    isThinking: Boolean,
    onMicTap: () -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = inputText,
            onValueChange = onInputChange,
            placeholder = {
                Text(
                    text = stringResource(R.string.input_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = GojoTextMuted,
                )
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { onSend() }),
            shape = RoundedCornerShape(24.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = GojoCyanGlow,
                unfocusedBorderColor = GojoBorderBright.copy(alpha = 0.45f),
                focusedContainerColor = GojoSurface,
                unfocusedContainerColor = GojoObsidian,
                focusedTextColor = GojoTextPrimary,
                unfocusedTextColor = GojoTextPrimary,
            ),
            modifier = Modifier
                .weight(1f)
                .testTag("command_input"),
        )

        if (inputText.isNotBlank()) {
            FilledIconButton(
                onClick = onSend,
                enabled = !isThinking,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("send_command_button"),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = GojoElectricBlue,
                    contentColor = GojoTextPrimary,
                ),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = stringResource(R.string.send_cd),
                )
            }
        }

        val isListeningOrSpeaking = coreState == CoreAnimState.LISTENING || coreState == CoreAnimState.SPEAKING
        FilledIconButton(
            onClick = onMicTap,
            shape = CircleShape,
            modifier = Modifier
                .size(52.dp)
                .testTag("mic_toggle_button"),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = when (coreState) {
                    CoreAnimState.LISTENING -> GojoCyanGlow
                    CoreAnimState.SPEAKING -> GojoAmberAlert
                    else -> GojoElectricBlue
                },
                contentColor = if (isListeningOrSpeaking) GojoVoidBlack else GojoTextPrimary,
            ),
        ) {
            Icon(
                imageVector = when (coreState) {
                    CoreAnimState.LISTENING -> Icons.Default.Stop
                    CoreAnimState.SPEAKING -> Icons.Default.MicOff
                    else -> Icons.Default.Mic
                },
                contentDescription = stringResource(R.string.mic_cd),
                modifier = Modifier.size(24.dp),
            )
        }
    }
}
