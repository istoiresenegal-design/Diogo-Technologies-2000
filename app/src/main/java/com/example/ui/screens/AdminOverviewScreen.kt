package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.DeviceRecord
import com.example.data.model.SyncedMessage
import com.example.data.model.UiState
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.components.MetricStatCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.formatTimestampMillis
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.IbmPlexMonoFontFamily
import com.example.ui.theme.LocalStatusColors
import java.util.Calendar

@Composable
fun AdminOverviewScreen(
    devicesState: UiState<List<DeviceRecord>>,
    messagesState: UiState<List<SyncedMessage>>,
    onOpenAllMessages: () -> Unit,
    onOpenDevices: () -> Unit
) {
    val strings = LocalAppStrings.current
    val statusColors = LocalStatusColors.current

    if (devicesState is UiState.Loading || messagesState is UiState.Loading) {
        LoadingStateView(label = strings.loading)
        return
    }
    if (devicesState is UiState.Error) {
        ErrorStateView(message = devicesState.message, retryLabel = strings.retry)
        return
    }
    if (messagesState is UiState.Error) {
        ErrorStateView(message = messagesState.message, retryLabel = strings.retry)
        return
    }

    val devices = (devicesState as UiState.Success).data
    val messages = (messagesState as UiState.Success).data

    val startOfTodayMillis = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    val onlineCount = devices.count { it.isOnline() && !it.revoked }
    val offlineCount = devices.size - onlineCount
    val todayCount = messages.count { it.receivedAt >= startOfTodayMillis }
    val unreadCount = messages.count { it.isUnread }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = strings.adminOverviewTitle,
                trailing = {
                    TextButton(onClick = onOpenDevices) {
                        Text(strings.navDevices)
                    }
                }
            )
        }

        // 6 KPI Cards (3x2 grid)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricStatCard(
                        title = strings.kpiTotalDevices,
                        value = devices.size.toString(),
                        icon = Icons.Outlined.Devices,
                        accentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    MetricStatCard(
                        title = strings.kpiTotalMessages,
                        value = messages.size.toString(),
                        icon = Icons.Outlined.Forum,
                        accentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricStatCard(
                        title = strings.kpiTodayMessages,
                        value = todayCount.toString(),
                        icon = Icons.Outlined.Today,
                        accentColor = statusColors.pending,
                        modifier = Modifier.weight(1f)
                    )
                    MetricStatCard(
                        title = strings.kpiUnreadMessages,
                        value = unreadCount.toString(),
                        icon = Icons.Outlined.MarkEmailUnread,
                        accentColor = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricStatCard(
                        title = strings.kpiOnlineDevices,
                        value = onlineCount.toString(),
                        icon = Icons.Outlined.Wifi,
                        accentColor = statusColors.online,
                        modifier = Modifier.weight(1f)
                    )
                    MetricStatCard(
                        title = strings.kpiOfflineDevices,
                        value = offlineCount.toString(),
                        icon = Icons.Outlined.WifiOff,
                        accentColor = statusColors.offline,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(4.dp))
            SectionHeader(
                title = strings.latestMessagesTitle,
                trailing = {
                    TextButton(onClick = onOpenAllMessages) {
                        Text(strings.navAdminMessages)
                    }
                }
            )
        }

        if (messages.isEmpty()) {
            item {
                EmptyStateView(
                    title = strings.emptyAdminMessagesTitle,
                    body = strings.emptyAdminMessagesBody
                )
            }
        } else {
            items(messages.take(10), key = { it.messageId.ifBlank { it.id } }) { msg ->
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenAllMessages() }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = msg.sender,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = IbmPlexMonoFontFamily
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (msg.isUnread) {
                                Spacer(modifier = Modifier.width(8.dp))
                                StatusPill(
                                    label = strings.kpiUnreadMessages,
                                    dotColor = MaterialTheme.colorScheme.primary,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    textColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        Text(
                            text = msg.body,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = msg.displaySourceApp,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (msg.displaySourceApp == "SMS") MaterialTheme.colorScheme.secondary
                                    else statusColors.online,
                                    maxLines = 1
                                )
                                Text(
                                    text = "• ${msg.deviceName}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = formatTimestampMillis(msg.receivedAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
