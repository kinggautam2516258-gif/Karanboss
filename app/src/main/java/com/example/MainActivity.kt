package com.example

import android.Manifest
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.core.configureAppCheck
import com.example.ui.screens.GojoHomeScreen
import com.example.ui.screens.GojoMemoryScreen
import com.example.ui.screens.GojoSettingsScreen
import com.example.ui.theme.GojoTheme
import com.example.viewmodel.GojoViewModel
import com.example.viewmodel.PermissionPromptEvent

private object GojoRoutes {
    const val HOME = "home"
    const val SETTINGS = "settings"
    const val MEMORY = "memory"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI or ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )

        setContent {
            GojoTheme {
                val viewModel: GojoViewModel = viewModel()
                val navController = rememberNavController()

                val messages by viewModel.messages.collectAsStateWithLifecycle()
                val coreState by viewModel.coreAnimState.collectAsStateWithLifecycle()
                val listeningMode by viewModel.listeningMode.collectAsStateWithLifecycle()
                val pipelineStage by viewModel.pipelineStage.collectAsStateWithLifecycle()
                val audioLevel by viewModel.audioLevel.collectAsStateWithLifecycle()
                val partialTranscript by viewModel.partialTranscript.collectAsStateWithLifecycle()
                val settings by viewModel.settings.collectAsStateWithLifecycle()
                val batteryTelemetry by viewModel.batteryTelemetry.collectAsStateWithLifecycle()
                val pendingAction by viewModel.pendingAction.collectAsStateWithLifecycle()
                val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
                val isThinking by viewModel.isThinking.collectAsStateWithLifecycle()
                val permissionSnapshot by viewModel.permissionSnapshot.collectAsStateWithLifecycle()
                val activeVoiceLabel by viewModel.activeVoiceLabel.collectAsStateWithLifecycle()
                val reminders by viewModel.reminders.collectAsStateWithLifecycle()
                val commandLogs by viewModel.commandLogs.collectAsStateWithLifecycle()

                val micPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) { granted ->
                    viewModel.refreshPermissions(grantedFromPrompt = granted)
                }

                val contactsPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) { _ ->
                    viewModel.refreshPermissions(grantedFromPrompt = false)
                }

                val callPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) { _ ->
                    viewModel.refreshPermissions(grantedFromPrompt = false)
                }

                LaunchedEffect(Unit) {
                    viewModel.refreshBattery()
                    viewModel.permissionEvents.collect { event ->
                        when (event) {
                            PermissionPromptEvent.RequestMicrophone -> {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                            PermissionPromptEvent.RequestContacts -> {
                                contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                            }
                            PermissionPromptEvent.RequestCallPhone -> {
                                callPermissionLauncher.launch(Manifest.permission.CALL_PHONE)
                            }
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = GojoRoutes.HOME,
                ) {
                    composable(GojoRoutes.HOME) {
                        GojoHomeScreen(
                            messages = messages,
                            coreState = coreState,
                            listeningMode = listeningMode,
                            pipelineStage = pipelineStage,
                            audioLevel = audioLevel,
                            partialTranscript = partialTranscript,
                            settings = settings,
                            batteryTelemetry = batteryTelemetry,
                            pendingAction = pendingAction,
                            statusBanner = statusBanner,
                            isThinking = isThinking,
                            onCoreTap = viewModel::onCoreTapped,
                            onToggleWakeStandby = viewModel::toggleWakeStandby,
                            onSendCommand = { viewModel.submitCommand(it, fromVoice = false) },
                            onConfirmCall = viewModel::confirmCall,
                            onConfirmWhatsApp = viewModel::confirmWhatsApp,
                            onSelectContact = viewModel::selectDisambiguatedContact,
                            onSubmitManualNumber = viewModel::submitManualNumber,
                            onPlayYouTubeVideo = viewModel::playYouTubeVideo,
                            onOpenYouTubeSearchExternal = viewModel::openYouTubeSearchExternal,
                            onCancelPending = viewModel::cancelPendingAction,
                            onDismissBanner = viewModel::dismissBanner,
                            onOpenSettings = { navController.navigate(GojoRoutes.SETTINGS) },
                            onOpenMemory = { navController.navigate(GojoRoutes.MEMORY) },
                        )
                    }

                    composable(GojoRoutes.SETTINGS) {
                        GojoSettingsScreen(
                            settings = settings,
                            permissionSnapshot = permissionSnapshot,
                            activeVoiceLabel = activeVoiceLabel,
                            onBack = { navController.popBackStack() },
                            onSelectProviderMode = viewModel::updateProviderMode,
                            onSaveGrokConfig = viewModel::saveGrokBackendConfig,
                            onWakeWordChanged = viewModel::setWakeWordEnabled,
                            onContinuousModeChanged = viewModel::setContinuousModeEnabled,
                            onAutoSpeakChanged = viewModel::setAutoSpeakEnabled,
                            onSpeechLanguageChanged = viewModel::setSpeechLanguage,
                            onPitchChanged = viewModel::setVoicePitch,
                            onRateChanged = viewModel::setVoiceRate,
                            onTestVoice = viewModel::testGojoVoice,
                            onRequestMic = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                            onRequestContacts = { contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS) },
                            onRequestCallPhone = { callPermissionLauncher.launch(Manifest.permission.CALL_PHONE) },
                        )
                    }

                    composable(GojoRoutes.MEMORY) {
                        GojoMemoryScreen(
                            reminders = reminders,
                            logs = commandLogs,
                            onBack = { navController.popBackStack() },
                            onToggleReminder = viewModel::toggleReminderDone,
                            onDeleteReminder = viewModel::deleteReminder,
                            onOpenCalendarReminder = viewModel::openCalendarForReminder,
                            onClearLogs = viewModel::clearLogs,
                        )
                    }
                }
            }
        }
    }
}
