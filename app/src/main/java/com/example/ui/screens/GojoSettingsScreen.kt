package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AiProviderMode
import com.example.data.GojoSettings
import com.example.data.SpeechLanguageMode
import com.example.ui.theme.GojoAmberAlert
import com.example.ui.theme.GojoBorderBright
import com.example.ui.theme.GojoBorderSubtle
import com.example.ui.theme.GojoCyanGlow
import com.example.ui.theme.GojoElectricBlue
import com.example.ui.theme.GojoObsidian
import com.example.ui.theme.GojoSurface
import com.example.ui.theme.GojoTextMuted
import com.example.ui.theme.GojoTextPrimary
import com.example.ui.theme.GojoTextSecondary
import com.example.ui.theme.GojoVerifiedEmerald
import com.example.ui.theme.GojoVoidBlack
import com.example.viewmodel.PermissionSnapshot
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GojoSettingsScreen(
    settings: GojoSettings,
    permissionSnapshot: PermissionSnapshot,
    activeVoiceLabel: String,
    onBack: () -> Unit,
    onSelectProviderMode: (AiProviderMode) -> Unit,
    onSaveGrokConfig: (url: String, model: String, token: String) -> Unit,
    onWakeWordChanged: (Boolean) -> Unit,
    onContinuousModeChanged: (Boolean) -> Unit,
    onAutoSpeakChanged: (Boolean) -> Unit,
    onSpeechLanguageChanged: (SpeechLanguageMode) -> Unit,
    onPitchChanged: (Float) -> Unit,
    onRateChanged: (Float) -> Unit,
    onTestVoice: () -> Unit,
    onRequestMic: () -> Unit,
    onRequestContacts: () -> Unit,
    onRequestCallPhone: () -> Unit,
) {
    BackHandler(onBack = onBack)

    var grokUrl by remember(settings.grokBackendUrl) { mutableStateOf(settings.grokBackendUrl) }
    var grokModel by remember(settings.grokModelName) { mutableStateOf(settings.grokModelName) }
    var grokToken by remember(settings.grokProxyToken) { mutableStateOf(settings.grokProxyToken) }
    var savedFeedback by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = GojoVoidBlack,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "GOJO BRAIN & VOICE",
                        style = MaterialTheme.typography.headlineSmall,
                        color = GojoTextPrimary,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back_cd),
                            tint = GojoCyanGlow,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = GojoVoidBlack),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier.widthIn(max = 640.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Section 1: Configurable AI Brain (Grok Secure Backend + Cloud AI)
                SettingsCard(
                    title = "AI BRAIN PROVIDER",
                    icon = Icons.Default.Psychology,
                ) {
                    Text(
                        text = "Grok API keys never live inside this APK. Point GOJO to your secure backend proxy URL to use Grok as primary brain.",
                        style = MaterialTheme.typography.bodySmall,
                        color = GojoTextSecondary,
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    AiProviderMode.entries.forEach { mode ->
                        val selected = settings.aiProviderMode == mode
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clickable { onSelectProviderMode(mode) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) GojoElectricBlue.copy(alpha = 0.16f) else GojoObsidian,
                            border = BorderStroke(
                                1.dp,
                                if (selected) GojoCyanGlow else GojoBorderSubtle,
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(
                                    selected = selected,
                                    onClick = { onSelectProviderMode(mode) },
                                    colors = RadioButtonDefaults.colors(selectedColor = GojoCyanGlow),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Column {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = GojoTextPrimary,
                                    )
                                    Text(
                                        text = mode.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = GojoTextSecondary,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = grokUrl,
                        onValueChange = {
                            grokUrl = it
                            savedFeedback = false
                        },
                        label = { Text("Grok Secure Backend URL") },
                        placeholder = { Text("https://your-backend.example.com/v1/chat/completions") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("grok_url_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = GojoCyanGlow,
                            unfocusedBorderColor = GojoBorderBright.copy(alpha = 0.45f),
                            focusedTextColor = GojoTextPrimary,
                            unfocusedTextColor = GojoTextPrimary,
                        ),
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Grok Model", style = MaterialTheme.typography.labelMedium, color = GojoTextSecondary)
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("grok-3-mini", "grok-3", "grok-2-latest").forEach { model ->
                            FilterChip(
                                selected = grokModel == model,
                                onClick = {
                                    grokModel = model
                                    savedFeedback = false
                                },
                                label = { Text(model) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = GojoCyanGlow.copy(alpha = 0.2f),
                                    selectedLabelColor = GojoCyanGlow,
                                ),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = grokToken,
                        onValueChange = {
                            grokToken = it
                            savedFeedback = false
                        },
                        label = { Text("Optional Proxy Session Token") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = GojoCyanGlow,
                            unfocusedBorderColor = GojoBorderBright.copy(alpha = 0.45f),
                            focusedTextColor = GojoTextPrimary,
                            unfocusedTextColor = GojoTextPrimary,
                        ),
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            onSaveGrokConfig(grokUrl, grokModel, grokToken)
                            savedFeedback = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_grok_config_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GojoCyanGlow,
                            contentColor = GojoVoidBlack,
                        ),
                    ) {
                        Text(
                            text = if (savedFeedback) "Configuration Saved" else "Save AI Provider Config",
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                // Section 2: Voice & Male Personality
                SettingsCard(
                    title = "VOICE & HEY GOJO ENGINE",
                    icon = Icons.Default.RecordVoiceOver,
                ) {
                    Text(
                        text = "Active Male Voice Profile: $activeVoiceLabel",
                        style = MaterialTheme.typography.labelMedium,
                        color = GojoCyanGlow,
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    SettingSwitchRow(
                        title = "Wake Word (\"Hey Gojo\")",
                        subtitle = "Hands-free standby activation in English, Hindi & Hinglish",
                        checked = settings.wakeWordEnabled,
                        onCheckedChange = onWakeWordChanged,
                    )
                    SettingSwitchRow(
                        title = "Continuous Conversation Mode",
                        subtitle = "Automatically re-listen after Gojo finishes speaking",
                        checked = settings.continuousModeEnabled,
                        onCheckedChange = onContinuousModeChanged,
                    )
                    SettingSwitchRow(
                        title = "Spoken Voice Output (TTS)",
                        subtitle = "Speak replies aloud with deep natural male tone",
                        checked = settings.autoSpeakEnabled,
                        onCheckedChange = onAutoSpeakChanged,
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Recognition Language", style = MaterialTheme.typography.labelMedium, color = GojoTextSecondary)
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SpeechLanguageMode.entries.forEach { lang ->
                            FilterChip(
                                selected = settings.speechLanguage == lang,
                                onClick = { onSpeechLanguageChanged(lang) },
                                label = { Text(lang.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = GojoCyanGlow.copy(alpha = 0.2f),
                                    selectedLabelColor = GojoCyanGlow,
                                ),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Voice Pitch (Deep Male): ${String.format(Locale.US, "%.2f", settings.voicePitch)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = GojoTextSecondary,
                    )
                    Slider(
                        value = settings.voicePitch,
                        onValueChange = onPitchChanged,
                        valueRange = 0.65f..1.20f,
                        colors = SliderDefaults.colors(thumbColor = GojoCyanGlow, activeTrackColor = GojoElectricBlue),
                    )

                    Text(
                        text = "Speech Rate: ${String.format(Locale.US, "%.2f", settings.voiceRate)}x",
                        style = MaterialTheme.typography.bodySmall,
                        color = GojoTextSecondary,
                    )
                    Slider(
                        value = settings.voiceRate,
                        onValueChange = onRateChanged,
                        valueRange = 0.75f..1.35f,
                        colors = SliderDefaults.colors(thumbColor = GojoCyanGlow, activeTrackColor = GojoElectricBlue),
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = onTestVoice,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("test_voice_button"),
                        border = BorderStroke(1.dp, GojoCyanGlow),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Test Gojo Male Voice")
                    }
                }

                // Section 3: Permissions & Device Automation Access
                SettingsCard(
                    title = "AUTOMATION PERMISSIONS",
                    icon = Icons.Default.Security,
                ) {
                    PermissionRow(
                        name = "Microphone (Voice & Wake Word)",
                        granted = permissionSnapshot.hasMic,
                        onRequest = onRequestMic,
                    )
                    PermissionRow(
                        name = "Contacts (Calling & WhatsApp Lookup)",
                        granted = permissionSnapshot.hasContacts,
                        onRequest = onRequestContacts,
                    )
                    PermissionRow(
                        name = "Phone Calls (Approved Direct Calling)",
                        granted = permissionSnapshot.hasCallPhone,
                        onRequest = onRequestCallPhone,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = GojoSurface,
        border = BorderStroke(1.dp, GojoBorderSubtle),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = GojoCyanGlow, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleSmall, color = GojoCyanGlow)
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = GojoTextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = GojoTextMuted)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = GojoVoidBlack,
                checkedTrackColor = GojoCyanGlow,
            ),
        )
    }
}

@Composable
private fun PermissionRow(
    name: String,
    granted: Boolean,
    onRequest: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyMedium, color = GojoTextPrimary)
            Text(
                text = if (granted) "Authorized" else "Not granted yet",
                style = MaterialTheme.typography.labelSmall,
                color = if (granted) GojoVerifiedEmerald else GojoAmberAlert,
            )
        }
        if (granted) {
            Icon(Icons.Default.CheckCircle, contentDescription = "Granted", tint = GojoVerifiedEmerald)
        } else {
            OutlinedButton(
                onClick = onRequest,
                border = BorderStroke(1.dp, GojoCyanGlow),
            ) {
                Text("Grant", color = GojoCyanGlow)
            }
        }
    }
}
