package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.Message
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SyncDisabled
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.DeviceRecord
import com.example.sms.DefaultSmsSupport
import com.example.ui.components.MetricStatCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.LocalStatusColors

@Composable
fun DeviceDashboardScreen(
    deviceName: String,
    syncEnabled: Boolean,
    currentDevice: DeviceRecord?,
    totalLocal: Int,
    syncedCount: Int,
    pendingCount: Int,
    failedCount: Int,
    permissionCheckTick: Int = 0,
    onToggleSync: (Boolean) -> Unit,
    onSyncNow: () -> Unit,
    onOpenLocalSms: () -> Unit
) {
    val strings = LocalAppStrings.current
    val statusColors = LocalStatusColors.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasSmsPermission by remember { mutableStateOf(DefaultSmsSupport.hasSmsPermissions(context)) }
    var isDefaultSms by remember { mutableStateOf(DefaultSmsSupport.isDefaultSmsApp(context)) }

    LaunchedEffect(permissionCheckTick) {
        hasSmsPermission = DefaultSmsSupport.hasSmsPermissions(context)
        isDefaultSms = DefaultSmsSupport.isDefaultSmsApp(context)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasSmsPermission = DefaultSmsSupport.hasSmsPermissions(context)
                isDefaultSms = DefaultSmsSupport.isDefaultSmsApp(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasSmsPermission = DefaultSmsSupport.hasSmsPermissions(context)
    }

    val defaultSmsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        isDefaultSms = DefaultSmsSupport.isDefaultSmsApp(context)
    }

    val isRevoked = currentDevice?.revoked == true

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Admin Revocation Banner
        if (isRevoked) {
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Block,
                            contentDescription = strings.statusRevoked,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(28.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = strings.revokedBannerTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = strings.revokedBannerBody,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        }

        // Master Opt-In Sync Hero Card
        item {
            Card(
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (syncEnabled && !isRevoked) statusColors.online.copy(alpha = 0.45f)
                    else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    if (syncEnabled && !isRevoked) statusColors.onlineContainer.copy(alpha = 0.35f)
                                    else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.45f),
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                )
                            )
                        )
                        .padding(20.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (syncEnabled && !isRevoked) statusColors.online.copy(alpha = 0.16f)
                                            else MaterialTheme.colorScheme.surfaceVariant
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (syncEnabled && !isRevoked) Icons.Rounded.Sync
                                        else Icons.Rounded.SyncDisabled,
                                        contentDescription = strings.syncMasterTitle,
                                        tint = if (syncEnabled && !isRevoked) statusColors.online
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = deviceName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    StatusPill(
                                        label = when {
                                            isRevoked -> strings.statusRevoked
                                            syncEnabled -> strings.statusActive
                                            else -> strings.statusPaused
                                        },
                                        dotColor = when {
                                            isRevoked -> MaterialTheme.colorScheme.error
                                            syncEnabled -> statusColors.online
                                            else -> statusColors.offline
                                        },
                                        containerColor = when {
                                            isRevoked -> MaterialTheme.colorScheme.errorContainer
                                            syncEnabled -> statusColors.onlineContainer
                                            else -> statusColors.offlineContainer
                                        },
                                        textColor = when {
                                            isRevoked -> MaterialTheme.colorScheme.onErrorContainer
                                            syncEnabled -> statusColors.online
                                            else -> statusColors.offline
                                        }
                                    )
                                }
                            }

                            Switch(
                                checked = syncEnabled && !isRevoked,
                                enabled = !isRevoked,
                                onCheckedChange = { checked ->
                                    if (checked && !hasSmsPermission) {
                                        permissionLauncher.launch(DefaultSmsSupport.requiredRuntimePermissions())
                                    }
                                    onToggleSync(checked)
                                },
                                colors = SwitchDefaults.colors(
                                    checkedTrackColor = statusColors.online
                                ),
                                modifier = Modifier.testTag("sync_master_switch")
                            )
                        }

                        Text(
                            text = if (syncEnabled && !isRevoked) strings.syncEnabledDesc else strings.syncDisabledDesc,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onSyncNow,
                                enabled = syncEnabled && !isRevoked,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sync_now_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.syncNow)
                            }
                            OutlinedButton(
                                onClick = onOpenLocalSms,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("open_local_sms_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Message,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.navSms)
                            }
                        }
                    }
                }
            }
        }

        // KPI Grid (2x2) + Auto-Hiding System Permissions Card
        item(key = "kpi_and_permissions") {
            Column(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MetricStatCard(
                            title = strings.statSynced,
                            value = syncedCount.toString(),
                            icon = Icons.Outlined.CloudDone,
                            accentColor = statusColors.online,
                            modifier = Modifier.weight(1f)
                        )
                        MetricStatCard(
                            title = strings.statPending,
                            value = pendingCount.toString(),
                            icon = Icons.Outlined.HourglassTop,
                            accentColor = statusColors.pending,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MetricStatCard(
                            title = strings.statFailed,
                            value = failedCount.toString(),
                            icon = Icons.Outlined.ErrorOutline,
                            accentColor = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                        MetricStatCard(
                            title = strings.statTotalLocal,
                            value = totalLocal.toString(),
                            icon = Icons.Outlined.Sms,
                            accentColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                AnimatedVisibility(
                    visible = !hasSmsPermission,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 16.dp)
                    ) {
                        SectionHeader(title = strings.permissionsCardTitle)
                        Spacer(modifier = Modifier.height(6.dp))
                        Card(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                // SMS Permission Row
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = strings.smsPermissionsLabel,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        StatusPill(
                                            label = strings.notGranted,
                                            dotColor = statusColors.pending,
                                            containerColor = statusColors.pendingContainer,
                                            textColor = statusColors.pending
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            permissionLauncher.launch(DefaultSmsSupport.requiredRuntimePermissions())
                                        },
                                        modifier = Modifier.testTag("grant_sms_permission_button")
                                    ) {
                                        Text(strings.grantPermission)
                                    }
                                }

                                // Default SMS App Row
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = strings.defaultSmsLabel,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "(${strings.optional})",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        StatusPill(
                                            label = if (isDefaultSms) strings.activeDefault else strings.notGranted,
                                            dotColor = if (isDefaultSms) statusColors.online else statusColors.offline,
                                            containerColor = if (isDefaultSms) statusColors.onlineContainer else statusColors.offlineContainer,
                                            textColor = if (isDefaultSms) statusColors.online else statusColors.offline
                                        )
                                    }
                                    AnimatedVisibility(visible = !isDefaultSms) {
                                        OutlinedButton(
                                            onClick = {
                                                DefaultSmsSupport.createDefaultSmsIntent(context)?.let { intent ->
                                                    defaultSmsLauncher.launch(intent)
                                                }
                                            },
                                            modifier = Modifier.testTag("set_default_sms_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.MarkEmailRead,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(strings.setDefaultSms)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Transparency & Consent Notice
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = strings.consentNoticeTitle,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = strings.consentNoticeBody,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
