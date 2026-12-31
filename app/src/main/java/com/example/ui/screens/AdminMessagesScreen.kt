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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.DeviceRecord
import com.example.data.model.SyncedMessage
import com.example.data.model.UiState
import com.example.media.rememberMessageSpeechController
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.components.StatusPill
import com.example.ui.components.formatTimestampMillis
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.IbmPlexMonoFontFamily
import com.example.ui.theme.LocalStatusColors
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Calendar

private enum class DateRangeFilter { ALL, TODAY, LAST_7_DAYS }
private const val PAGE_SIZE = 20

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminMessagesScreen(
    messagesState: UiState<List<SyncedMessage>>,
    devicesState: UiState<List<DeviceRecord>>,
    onMarkRead: (String, Boolean) -> Unit,
    onDeleteMessage: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    val statusColors = LocalStatusColors.current
    val speechController = rememberMessageSpeechController()
    val speakingId by speechController.speakingId.collectAsStateWithLifecycle()
    val preferredLang = if (strings.navHome == "Accueil") "fr" else "ar"

    var searchQuery by remember { mutableStateOf("") }
    var selectedDeviceId by remember { mutableStateOf<String?>(null) }
    var selectedSourceApp by remember { mutableStateOf<String?>(null) }
    var dateFilter by remember { mutableStateOf(DateRangeFilter.ALL) }
    var currentPage by remember { mutableIntStateOf(0) }
    var detailMessage by remember { mutableStateOf<SyncedMessage?>(null) }
    var deleteConfirmId by remember { mutableStateOf<String?>(null) }

    when (messagesState) {
        is UiState.Loading -> LoadingStateView(label = strings.loading)
        is UiState.Error -> ErrorStateView(message = messagesState.message, retryLabel = strings.retry)
        is UiState.Success -> {
            val allMessages = messagesState.data
            val devices = (devicesState as? UiState.Success)?.data.orEmpty()

            val availableApps by remember(allMessages) {
                derivedStateOf {
                    allMessages.map { it.displaySourceApp }.distinct().sorted()
                }
            }

            LaunchedEffect(availableApps) {
                if (selectedSourceApp != null && selectedSourceApp !in availableApps) {
                    selectedSourceApp = null
                }
            }

            LaunchedEffect(devices) {
                if (selectedDeviceId != null && devices.none { it.deviceId == selectedDeviceId }) {
                    selectedDeviceId = null
                }
            }

            val filtered by remember(allMessages, searchQuery, selectedDeviceId, selectedSourceApp, dateFilter) {
                derivedStateOf {
                    val now = System.currentTimeMillis()
                    val startOfToday = Calendar.getInstance().apply {
                        set(Calendar.HOUR_OF_DAY, 0)
                        set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }.timeInMillis
                    val sevenDaysAgo = now - 7L * 24L * 60L * 60L * 1000L
                    val q = searchQuery.trim()

                    allMessages.filter { msg ->
                        val okDevice = selectedDeviceId == null || msg.deviceId == selectedDeviceId
                        val okApp = selectedSourceApp == null || msg.displaySourceApp == selectedSourceApp
                        val okDate = when (dateFilter) {
                            DateRangeFilter.ALL -> true
                            DateRangeFilter.TODAY -> msg.receivedAt >= startOfToday
                            DateRangeFilter.LAST_7_DAYS -> msg.receivedAt >= sevenDaysAgo
                        }
                        val okQuery = q.isEmpty() ||
                            msg.sender.contains(q, ignoreCase = true) ||
                            msg.body.contains(q, ignoreCase = true) ||
                            msg.displaySourceApp.contains(q, ignoreCase = true)
                        okDevice && okApp && okDate && okQuery
                    }
                }
            }

            val totalPages = ((filtered.size + PAGE_SIZE - 1) / PAGE_SIZE).coerceAtLeast(1)
            val safePage = currentPage.coerceIn(0, totalPages - 1)
            val pageItems = filtered.drop(safePage * PAGE_SIZE).take(PAGE_SIZE)

            Column(modifier = Modifier.fillMaxSize()) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = {
                        searchQuery = it
                        currentPage = 0
                    },
                    placeholder = { Text(strings.searchSmsPlaceholder) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .testTag("admin_sms_search_input")
                )

                // Date & Device Filter Chips
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FilterChip(
                            selected = dateFilter == DateRangeFilter.ALL,
                            onClick = { dateFilter = DateRangeFilter.ALL; currentPage = 0 },
                            label = { Text(strings.filterAll) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = dateFilter == DateRangeFilter.TODAY,
                            onClick = { dateFilter = DateRangeFilter.TODAY; currentPage = 0 },
                            label = { Text(strings.filterToday) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = dateFilter == DateRangeFilter.LAST_7_DAYS,
                            onClick = { dateFilter = DateRangeFilter.LAST_7_DAYS; currentPage = 0 },
                            label = { Text(strings.filterLast7Days) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = selectedDeviceId == null,
                            onClick = { selectedDeviceId = null; currentPage = 0 },
                            label = { Text(strings.filterDeviceAll) }
                        )
                    }
                    items(devices, key = { it.deviceId.ifBlank { it.id } }) { dev ->
                        FilterChip(
                            selected = selectedDeviceId == dev.deviceId,
                            onClick = { selectedDeviceId = dev.deviceId; currentPage = 0 },
                            label = { Text(dev.deviceName) }
                        )
                    }
                    if (availableApps.size > 1) {
                        item {
                            FilterChip(
                                selected = selectedSourceApp == null,
                                onClick = { selectedSourceApp = null; currentPage = 0 },
                                label = { Text(strings.filterAppAll) }
                            )
                        }
                        items(availableApps, key = { "app_$it" }) { appName ->
                            FilterChip(
                                selected = selectedSourceApp == appName,
                                onClick = { selectedSourceApp = appName; currentPage = 0 },
                                label = { Text(appName) }
                            )
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    EmptyStateView(
                        title = strings.emptyAdminMessagesTitle,
                        body = strings.emptyAdminMessagesBody,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(pageItems, key = { it.messageId.ifBlank { it.id } }) { msg ->
                            Card(
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                ),
                                border = BorderStroke(
                                    1.dp,
                                    if (msg.isUnread) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                    else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { detailMessage = msg }
                                    .testTag("admin_sms_card_${msg.messageId}")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                        Spacer(modifier = Modifier.width(4.dp))
                                        val isSpeaking = speakingId == msg.messageId
                                        IconButton(
                                            onClick = {
                                                speechController.toggleSpeak(
                                                    id = msg.messageId,
                                                    text = "${msg.sender}. ${msg.body}",
                                                    preferredLangCode = preferredLang
                                                )
                                            },
                                            modifier = Modifier.testTag("admin_tts_card_${msg.messageId}")
                                        ) {
                                            Icon(
                                                imageVector = if (isSpeaking) Icons.Outlined.StopCircle
                                                else Icons.AutoMirrored.Outlined.VolumeUp,
                                                contentDescription = if (isSpeaking) strings.stopListening else strings.listenMessage,
                                                tint = if (isSpeaking) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        StatusPill(
                                            label = if (msg.isUnread) strings.kpiUnreadMessages else strings.statusSynced,
                                            dotColor = if (msg.isUnread) MaterialTheme.colorScheme.primary else statusColors.online,
                                            containerColor = if (msg.isUnread) MaterialTheme.colorScheme.primaryContainer else statusColors.onlineContainer,
                                            textColor = if (msg.isUnread) MaterialTheme.colorScheme.onPrimaryContainer else statusColors.online
                                        )
                                    }
                                    Text(
                                        text = msg.body,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3,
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

                    // Pagination Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { currentPage = (safePage - 1).coerceAtLeast(0) },
                            enabled = safePage > 0
                        ) {
                            Text(strings.previousPage)
                        }
                        Text(
                            text = "${strings.pageIndicator} ${safePage + 1} / $totalPages",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = { currentPage = (safePage + 1).coerceAtMost(totalPages - 1) },
                            enabled = safePage < totalPages - 1
                        ) {
                            Text(strings.nextPage)
                        }
                    }
                }
            }
        }
    }

    detailMessage?.let { msg ->
        ModalBottomSheet(onDismissRequest = { detailMessage = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = strings.messageDetails,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                DetailRow(label = strings.sourceAppLabel, value = msg.displaySourceApp)
                DetailRow(label = strings.senderLabel, value = msg.sender, mono = true)
                DetailRow(label = strings.deviceLabel, value = msg.deviceName)
                DetailRow(label = strings.receivedAtLabel, value = formatTimestampMillis(msg.receivedAt), mono = true)
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = msg.body,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(16.dp)
                    )
                }
                val isSpeakingDetail = speakingId == msg.messageId
                OutlinedButton(
                    onClick = {
                        speechController.toggleSpeak(
                            id = msg.messageId,
                            text = "${msg.sender}. ${msg.body}",
                            preferredLangCode = preferredLang
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_tts_detail_button")
                ) {
                    Icon(
                        imageVector = if (isSpeakingDetail) Icons.Outlined.StopCircle
                        else Icons.AutoMirrored.Outlined.VolumeUp,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (isSpeakingDetail) strings.stopListening else strings.listenMessage)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            onMarkRead(msg.messageId, msg.isUnread)
                            detailMessage = null
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (msg.isUnread) Icons.Outlined.DoneAll else Icons.Outlined.MarkEmailUnread,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (msg.isUnread) strings.markAsRead else strings.markAsUnread)
                    }
                    OutlinedButton(
                        onClick = {
                            deleteConfirmId = msg.messageId
                            detailMessage = null
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.delete)
                    }
                }
                TextButton(
                    onClick = { detailMessage = null },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(strings.close)
                }
            }
        }
    }

    deleteConfirmId?.let { id ->
        AlertDialog(
            onDismissRequest = { deleteConfirmId = null },
            title = { Text(strings.confirmDeleteTitle) },
            text = { Text(strings.confirmDeleteBody) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteMessage(id)
                        deleteConfirmId = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(strings.delete)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmId = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}
