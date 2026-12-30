package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.DeviceRecord
import com.example.data.model.UiState
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.formatTimestampMillis
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.IbmPlexMonoFontFamily
import com.example.ui.theme.LocalStatusColors

@Composable
fun DevicesScreen(
    devicesState: UiState<List<DeviceRecord>>,
    currentDeviceId: String,
    isAdminView: Boolean,
    onRenameCurrentDevice: (String) -> Unit,
    onRemoveOwnDevice: (String) -> Unit,
    onAdminSetRevoked: (String, Boolean) -> Unit
) {
    val strings = LocalAppStrings.current
    val statusColors = LocalStatusColors.current

    var renameTarget by remember { mutableStateOf<DeviceRecord?>(null) }
    var renameText by remember { mutableStateOf("") }

    when (devicesState) {
        is UiState.Loading -> LoadingStateView(label = strings.loading)
        is UiState.Error -> ErrorStateView(message = devicesState.message, retryLabel = strings.retry)
        is UiState.Success -> {
            val devices = devicesState.data
            if (devices.isEmpty()) {
                EmptyStateView(
                    title = strings.emptyDevicesTitle,
                    body = strings.emptyDevicesBody,
                    icon = Icons.Outlined.PhoneAndroid
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        SectionHeader(
                            title = if (isAdminView) strings.fleetDevicesTitle else strings.myDeviceTitle
                        )
                    }
                    items(devices, key = { it.deviceId.ifBlank { it.id } }) { dev ->
                        val online = dev.isOnline()
                        val isThisDevice = dev.deviceId == currentDeviceId
                        Card(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            border = BorderStroke(
                                1.dp,
                                if (dev.revoked) MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                                else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                if (dev.revoked) MaterialTheme.colorScheme.errorContainer
                                                else MaterialTheme.colorScheme.primaryContainer
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.PhoneAndroid,
                                            contentDescription = dev.deviceName,
                                            tint = if (dev.revoked) MaterialTheme.colorScheme.error
                                            else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = dev.deviceName,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = dev.userEmail,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    StatusPill(
                                        label = when {
                                            dev.revoked -> strings.statusRevoked
                                            online -> strings.statusOnline
                                            else -> strings.statusOffline
                                        },
                                        dotColor = when {
                                            dev.revoked -> MaterialTheme.colorScheme.error
                                            online -> statusColors.online
                                            else -> statusColors.offline
                                        },
                                        containerColor = when {
                                            dev.revoked -> MaterialTheme.colorScheme.errorContainer
                                            online -> statusColors.onlineContainer
                                            else -> statusColors.offlineContainer
                                        },
                                        textColor = when {
                                            dev.revoked -> MaterialTheme.colorScheme.onErrorContainer
                                            online -> statusColors.online
                                            else -> statusColors.offline
                                        }
                                    )
                                }

                                DetailRow(
                                    label = strings.deviceIdLabel,
                                    value = dev.deviceId,
                                    mono = true
                                )
                                DetailRow(
                                    label = strings.lastSeenLabel,
                                    value = dev.lastSeen?.toDate()?.time?.let { formatTimestampMillis(it) }
                                        ?: strings.neverSynced,
                                    mono = true
                                )
                                DetailRow(
                                    label = strings.syncedMessagesCountLabel,
                                    value = dev.messageCount.toString(),
                                    mono = true
                                )

                                Spacer(modifier = Modifier.height(2.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (isThisDevice) {
                                        OutlinedButton(
                                            onClick = {
                                                renameTarget = dev
                                                renameText = dev.deviceName
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("rename_device_button")
                                        ) {
                                            Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(strings.renameDevice)
                                        }
                                    }

                                    if (isAdminView) {
                                        Button(
                                            onClick = { onAdminSetRevoked(dev.deviceId, !dev.revoked) },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (dev.revoked) statusColors.online
                                                else MaterialTheme.colorScheme.error,
                                                contentColor = MaterialTheme.colorScheme.onError
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("admin_revoke_device_${dev.deviceId}")
                                        ) {
                                            Icon(
                                                imageVector = if (dev.revoked) Icons.Outlined.CheckCircle else Icons.Outlined.Block,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(if (dev.revoked) strings.restoreAccess else strings.revokeAccess)
                                        }
                                    } else if (!isThisDevice) {
                                        OutlinedButton(
                                            onClick = { onRemoveOwnDevice(dev.deviceId) },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(strings.removeDevice)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    renameTarget?.let {
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(strings.renameDevice) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it.take(100) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rename_device_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameCurrentDevice(renameText)
                        renameTarget = null
                    },
                    enabled = renameText.isNotBlank()
                ) {
                    Text(strings.save)
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}
