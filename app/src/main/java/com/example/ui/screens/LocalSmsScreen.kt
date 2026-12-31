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
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material3.Button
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.LocalSmsEntity
import com.example.data.local.LocalSyncStatus
import com.example.media.rememberMessageSpeechController
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusPill
import com.example.ui.components.formatTimestampMillis
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.IbmPlexMonoFontFamily
import com.example.ui.theme.LocalStatusColors
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalSmsScreen(
    messages: List<LocalSmsEntity>,
    onSyncSingle: (String) -> Unit,
    onDeleteLocal: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    val statusColors = LocalStatusColors.current
    val speechController = rememberMessageSpeechController()
    val speakingId by speechController.speakingId.collectAsStateWithLifecycle()
    val preferredLang = if (strings.navHome == "Accueil") "fr" else "ar"

    var searchQuery by remember { mutableStateOf("") }
    var selectedStatus by remember { mutableStateOf<LocalSyncStatus?>(null) }
    var selectedMessage by remember { mutableStateOf<LocalSmsEntity?>(null) }

    val filteredMessages by remember(messages, searchQuery, selectedStatus) {
        derivedStateOf {
            messages.filter { msg ->
                val matchesStatus = selectedStatus == null || msg.syncStatus == selectedStatus?.value
                val q = searchQuery.trim()
                val matchesQuery = q.isEmpty() ||
                    msg.sender.contains(q, ignoreCase = true) ||
                    msg.body.contains(q, ignoreCase = true)
                matchesStatus && matchesQuery
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text(strings.searchSmsPlaceholder) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .testTag("local_sms_search_input")
        )

        // Status Filter Chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilterChip(
                    selected = selectedStatus == null,
                    onClick = { selectedStatus = null },
                    label = { Text(strings.filterAll) }
                )
            }
            item {
                FilterChip(
                    selected = selectedStatus == LocalSyncStatus.SYNCED,
                    onClick = { selectedStatus = LocalSyncStatus.SYNCED },
                    label = { Text(strings.statusSynced) }
                )
            }
            item {
                FilterChip(
                    selected = selectedStatus == LocalSyncStatus.PENDING,
                    onClick = { selectedStatus = LocalSyncStatus.PENDING },
                    label = { Text(strings.statusPending) }
                )
            }
            item {
                FilterChip(
                    selected = selectedStatus == LocalSyncStatus.FAILED,
                    onClick = { selectedStatus = LocalSyncStatus.FAILED },
                    label = { Text(strings.statusFailed) }
                )
            }
            item {
                FilterChip(
                    selected = selectedStatus == LocalSyncStatus.LOCAL_ONLY,
                    onClick = { selectedStatus = LocalSyncStatus.LOCAL_ONLY },
                    label = { Text(strings.statusLocalOnly) }
                )
            }
        }

        if (filteredMessages.isEmpty()) {
            EmptyStateView(
                title = strings.emptyLocalSmsTitle,
                body = strings.emptyLocalSmsBody,
                icon = Icons.Outlined.Sms,
                modifier = Modifier.weight(1f)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredMessages, key = { it.messageId }) { msg ->
                    val statusEnum = LocalSyncStatus.fromRaw(msg.syncStatus)
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedMessage = msg }
                            .testTag("local_sms_card_${msg.messageId}")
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
                                    modifier = Modifier.testTag("local_tts_card_${msg.messageId}")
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
                                    label = when (statusEnum) {
                                        LocalSyncStatus.SYNCED -> strings.statusSynced
                                        LocalSyncStatus.PENDING -> strings.statusPending
                                        LocalSyncStatus.FAILED -> strings.statusFailed
                                        LocalSyncStatus.LOCAL_ONLY -> strings.statusLocalOnly
                                    },
                                    dotColor = when (statusEnum) {
                                        LocalSyncStatus.SYNCED -> statusColors.online
                                        LocalSyncStatus.PENDING -> statusColors.pending
                                        LocalSyncStatus.FAILED -> MaterialTheme.colorScheme.error
                                        LocalSyncStatus.LOCAL_ONLY -> statusColors.offline
                                    },
                                    containerColor = when (statusEnum) {
                                        LocalSyncStatus.SYNCED -> statusColors.onlineContainer
                                        LocalSyncStatus.PENDING -> statusColors.pendingContainer
                                        LocalSyncStatus.FAILED -> MaterialTheme.colorScheme.errorContainer
                                        LocalSyncStatus.LOCAL_ONLY -> statusColors.offlineContainer
                                    },
                                    textColor = when (statusEnum) {
                                        LocalSyncStatus.SYNCED -> statusColors.online
                                        LocalSyncStatus.PENDING -> statusColors.pending
                                        LocalSyncStatus.FAILED -> MaterialTheme.colorScheme.onErrorContainer
                                        LocalSyncStatus.LOCAL_ONLY -> statusColors.offline
                                    }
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
                                        text = msg.sourceApp.ifBlank { "SMS" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (msg.sourceApp.ifBlank { "SMS" } == "SMS") MaterialTheme.colorScheme.secondary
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

    selectedMessage?.let { msg ->
        val statusEnum = LocalSyncStatus.fromRaw(msg.syncStatus)
        ModalBottomSheet(
            onDismissRequest = { selectedMessage = null }
        ) {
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
                DetailRow(label = strings.sourceAppLabel, value = msg.sourceApp.ifBlank { "SMS" })
                DetailRow(label = strings.senderLabel, value = msg.sender, mono = true)
                DetailRow(label = strings.deviceLabel, value = msg.deviceName)
                DetailRow(label = strings.receivedAtLabel, value = formatTimestampMillis(msg.receivedAt), mono = true)
                if (!msg.lastError.isNullOrBlank()) {
                    Text(
                        text = msg.lastError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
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
                        .testTag("local_tts_detail_button")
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
                    if (statusEnum != LocalSyncStatus.SYNCED) {
                        Button(
                            onClick = {
                                onSyncSingle(msg.messageId)
                                selectedMessage = null
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.syncThisMessage)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            onDeleteLocal(msg.messageId)
                            selectedMessage = null
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.delete)
                    }
                }
                TextButton(
                    onClick = { selectedMessage = null },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(strings.close)
                }
            }
        }
    }
}

@Composable
internal fun DetailRow(label: String, value: String, mono: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = if (mono) MaterialTheme.typography.labelSmall.copy(fontFamily = IbmPlexMonoFontFamily)
            else MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}
