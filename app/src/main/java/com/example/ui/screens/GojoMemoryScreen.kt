package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CommandLogEntity
import com.example.data.ReminderEntity
import com.example.ui.theme.GojoAmberAlert
import com.example.ui.theme.GojoBorderSubtle
import com.example.ui.theme.GojoCyanGlow
import com.example.ui.theme.GojoSurface
import com.example.ui.theme.GojoTextMuted
import com.example.ui.theme.GojoTextPrimary
import com.example.ui.theme.GojoTextSecondary
import com.example.ui.theme.GojoVerifiedEmerald
import com.example.ui.theme.GojoVoidBlack
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GojoMemoryScreen(
    reminders: List<ReminderEntity>,
    logs: List<CommandLogEntity>,
    onBack: () -> Unit,
    onToggleReminder: (ReminderEntity) -> Unit,
    onDeleteReminder: (ReminderEntity) -> Unit,
    onOpenCalendarReminder: (String) -> Unit,
    onClearLogs: () -> Unit,
) {
    BackHandler(onBack = onBack)
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    Scaffold(
        containerColor = GojoVoidBlack,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "REMINDERS & LOGS",
                        style = MaterialTheme.typography.headlineSmall,
                        color = GojoTextPrimary,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("memory_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back_cd),
                            tint = GojoCyanGlow,
                        )
                    }
                },
                actions = {
                    if (selectedTab == 1 && logs.isNotEmpty()) {
                        TextButton(onClick = onClearLogs) {
                            Text("Clear", color = GojoCyanGlow)
                        }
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
                .navigationBarsPadding(),
        ) {
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = GojoVoidBlack,
                contentColor = GojoCyanGlow,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                        color = GojoCyanGlow,
                    )
                },
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Reminders (${reminders.size})") },
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Action Logs (${logs.size})") },
                )
            }

            if (selectedTab == 0) {
                if (reminders.isEmpty()) {
                    EmptyMemoryState(
                        title = "No Reminders Yet",
                        subtitle = "Say \"Gojo, 5 baje gym ka reminder lagao\" and Gojo will track it here.",
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(reminders, key = { it.id }) { reminder ->
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = GojoSurface,
                                border = BorderStroke(1.dp, GojoBorderSubtle),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = reminder.isCompleted,
                                        onCheckedChange = { onToggleReminder(reminder) },
                                        colors = CheckboxDefaults.colors(checkedColor = GojoCyanGlow),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = reminder.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (reminder.isCompleted) GojoTextMuted else GojoTextPrimary,
                                            textDecoration = if (reminder.isCompleted) TextDecoration.LineThrough else null,
                                        )
                                        Text(
                                            text = reminder.timeLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = GojoCyanGlow,
                                        )
                                    }
                                    IconButton(onClick = { onOpenCalendarReminder(reminder.title) }) {
                                        Icon(
                                            Icons.Default.CalendarMonth,
                                            contentDescription = "Add to Calendar",
                                            tint = GojoTextSecondary,
                                        )
                                    }
                                    IconButton(onClick = { onDeleteReminder(reminder) }) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Delete reminder",
                                            tint = GojoTextMuted,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (logs.isEmpty()) {
                    EmptyMemoryState(
                        title = "No Action Logs Yet",
                        subtitle = "Every verified phone command executed by Gojo is recorded here.",
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(logs, key = { it.id }) { log ->
                            val timeStr = SimpleDateFormat("hh:mm a, dd MMM", Locale.getDefault())
                                .format(Date(log.createdAtMillis))
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = GojoSurface,
                                border = BorderStroke(1.dp, GojoBorderSubtle),
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = if (log.verifiedSuccess) {
                                                    Icons.Default.CheckCircle
                                                } else {
                                                    Icons.Default.ErrorOutline
                                                },
                                                contentDescription = null,
                                                tint = if (log.verifiedSuccess) GojoVerifiedEmerald else GojoAmberAlert,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = log.actionType,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (log.verifiedSuccess) GojoVerifiedEmerald else GojoAmberAlert,
                                            )
                                        }
                                        Text(
                                            text = timeStr,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = GojoTextMuted,
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = log.outcomeSummary,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = GojoTextPrimary,
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = "Input: ${log.userCommand} • ${log.providerUsed}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = GojoTextSecondary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyMemoryState(title: String, subtitle: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Default.NotificationsActive,
            contentDescription = null,
            tint = GojoCyanGlow.copy(alpha = 0.65f),
            modifier = Modifier.size(48.dp),
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, color = GojoTextPrimary)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = GojoTextSecondary,
        )
    }
}
