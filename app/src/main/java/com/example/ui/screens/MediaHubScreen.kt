package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.preferences.AppPreferences
import com.example.ui.components.EmptyStateView
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.LocalStatusColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class PickedMediaMeta(
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val isVideo: Boolean
)

/**
 * Policy-compliant Voice Note player & Photo/Video viewer using Android's zero-permission
 * Photo Picker (PickMultipleVisualMedia) and Storage Access Framework (OpenMultipleDocuments).
 * No broad storage permissions (READ_MEDIA_* / READ_EXTERNAL_STORAGE) are requested.
 */
@Composable
fun MediaHubScreen() {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val statusColors = LocalStatusColors.current
    val scope = rememberCoroutineScope()
    val prefs = remember(context) { AppPreferences(context.applicationContext) }

    var selectedTab by remember { mutableIntStateOf(0) }
    var voiceUris by remember { mutableStateOf<List<String>>(emptyList()) }
    var mediaUris by remember { mutableStateOf<List<String>>(emptyList()) }
    var viewerItem by remember { mutableStateOf<PickedMediaMeta?>(null) }

    // Audio playback state
    var playingUri by remember { mutableStateOf<String?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var currentPosMs by remember { mutableIntStateOf(0) }
    var durationMs by remember { mutableIntStateOf(0) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    val mediaPlayerHolder = remember { arrayOfNulls<MediaPlayer>(1) }

    fun releasePlayer() {
        try {
            mediaPlayerHolder[0]?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayerHolder[0]?.release()
        } catch (_: Exception) {
        }
        mediaPlayerHolder[0] = null
        playingUri = null
        isPlaying = false
        currentPosMs = 0
        durationMs = 0
    }

    DisposableEffect(Unit) {
        onDispose { releasePlayer() }
    }

    LaunchedEffect(Unit) {
        voiceUris = prefs.getVoiceUris()
        mediaUris = prefs.getMediaUris()
    }

    LaunchedEffect(isPlaying, playingUri) {
        while (isPlaying && mediaPlayerHolder[0] != null) {
            try {
                currentPosMs = mediaPlayerHolder[0]?.currentPosition ?: 0
            } catch (_: Exception) {
                break
            }
            delay(250L)
        }
    }

    fun toggleAudio(uriString: String) {
        playbackError = null
        val activePlayer = mediaPlayerHolder[0]
        if (playingUri == uriString && activePlayer != null) {
            if (activePlayer.isPlaying) {
                activePlayer.pause()
                isPlaying = false
            } else {
                activePlayer.start()
                isPlaying = true
            }
            return
        }
        releasePlayer()
        try {
            val uri = Uri.parse(uriString)
            val player = MediaPlayer().apply {
                setDataSource(context, uri)
                setOnPreparedListener { mp ->
                    durationMs = mp.duration.coerceAtLeast(0)
                    mp.start()
                    isPlaying = true
                }
                setOnCompletionListener {
                    isPlaying = false
                    currentPosMs = durationMs
                }
                setOnErrorListener { _, _, _ ->
                    playbackError = strings.audioPlaybackError
                    releasePlayer()
                    true
                }
                prepareAsync()
            }
            mediaPlayerHolder[0] = player
            playingUri = uriString
        } catch (_: Exception) {
            playbackError = strings.audioPlaybackError
            releasePlayer()
        }
    }

    val voicePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            val added = uris.map { uri ->
                tryPersistReadPermission(context, uri)
                uri.toString()
            }
            scope.launch {
                prefs.addVoiceUris(added)
                voiceUris = prefs.getVoiceUris()
            }
        }
    }

    val visualPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 25)
    ) { uris ->
        if (uris.isNotEmpty()) {
            val added = uris.map { uri ->
                tryPersistReadPermission(context, uri)
                uri.toString()
            }
            scope.launch {
                prefs.addMediaUris(added)
                mediaUris = prefs.getMediaUris()
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Explicit Privacy Notice (Zero-Permission Android OS compliance)
        Card(
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = strings.mediaPrivacyNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text(strings.mediaTabVoice, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                icon = { Icon(Icons.Outlined.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.testTag("media_tab_voice")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text(strings.mediaTabGallery, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                icon = { Icon(Icons.Outlined.PermMedia, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.testTag("media_tab_gallery")
            )
        }

        if (selectedTab == 0) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = { voicePickerLauncher.launch(arrayOf("audio/*")) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("pick_voice_note_button")
                ) {
                    Icon(Icons.Outlined.AudioFile, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.pickVoiceNote)
                }

                playbackError?.let { err ->
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                if (voiceUris.isEmpty()) {
                    EmptyStateView(
                        title = strings.noVoiceNotesTitle,
                        body = strings.noVoiceNotesBody,
                        icon = Icons.Outlined.GraphicEq,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(voiceUris, key = { it }) { uriString ->
                            val meta = remember(uriString) { resolveMediaMeta(context, uriString) }
                            val isActive = playingUri == uriString
                            Card(
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                ),
                                border = BorderStroke(
                                    1.dp,
                                    if (isActive) statusColors.online.copy(alpha = 0.55f)
                                    else MaterialTheme.colorScheme.outlineVariant
                                )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        IconButton(
                                            onClick = { toggleAudio(uriString) },
                                            modifier = Modifier.testTag("audio_play_toggle")
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(38.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = if (isActive && isPlaying) Icons.Outlined.Pause
                                                    else Icons.Outlined.PlayArrow,
                                                    contentDescription = if (isActive && isPlaying) strings.pauseAudio else strings.playAudio,
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = meta.displayName,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = strings.voiceNoteBadge,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = statusColors.online
                                            )
                                        }
                                        IconButton(onClick = { shareMediaUri(context, meta.uri, meta.mimeType) }) {
                                            Icon(
                                                imageVector = Icons.Outlined.Share,
                                                contentDescription = strings.shareFile,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                if (playingUri == uriString) releasePlayer()
                                                scope.launch {
                                                    prefs.removeVoiceUri(uriString)
                                                    voiceUris = prefs.getVoiceUris()
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.DeleteOutline,
                                                contentDescription = strings.removeItem,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }

                                    if (isActive && durationMs > 0) {
                                        Slider(
                                            value = currentPosMs.coerceIn(0, durationMs).toFloat(),
                                            onValueChange = { pos ->
                                                currentPosMs = pos.toInt()
                                                try {
                                                    mediaPlayerHolder[0]?.seekTo(pos.toInt())
                                                } catch (_: Exception) {
                                                }
                                            },
                                            valueRange = 0f..durationMs.toFloat()
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = formatDurationMs(currentPosMs),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = formatDurationMs(durationMs),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = {
                        visualPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("pick_photos_videos_button")
                ) {
                    Icon(Icons.Outlined.PermMedia, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.pickPhotosVideos)
                }

                if (mediaUris.isEmpty()) {
                    EmptyStateView(
                        title = strings.noMediaTitle,
                        body = strings.noMediaBody,
                        icon = Icons.Outlined.PermMedia,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(mediaUris, key = { it }) { uriString ->
                            val meta = remember(uriString) { resolveMediaMeta(context, uriString) }
                            MediaGridTile(
                                meta = meta,
                                badgeLabel = if (meta.isVideo) strings.videoBadge else strings.photoBadge,
                                removeContentDescription = strings.removeItem,
                                onOpen = {
                                    releasePlayer()
                                    viewerItem = meta
                                },
                                onRemove = {
                                    scope.launch {
                                        prefs.removeMediaUri(uriString)
                                        mediaUris = prefs.getMediaUris()
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    viewerItem?.let { item ->
        Dialog(
            onDismissRequest = { viewerItem = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                if (item.isVideo) {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                val controller = MediaController(ctx)
                                controller.setAnchorView(this)
                                setMediaController(controller)
                                setVideoURI(item.uri)
                                setOnPreparedListener { start() }
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .align(Alignment.Center)
                    )
                } else {
                    val fullBitmap by produceState<ImageBitmap?>(initialValue = null, item.uri) {
                        value = withContext(Dispatchers.IO) {
                            decodeSampledImage(context, item.uri, maxDim = 1600)?.asImageBitmap()
                        }
                    }
                    fullBitmap?.let { bmp ->
                        Image(
                            bitmap = bmp,
                            contentDescription = item.displayName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .align(Alignment.Center)
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = { viewerItem = null }) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = strings.close,
                            tint = Color.White
                        )
                    }
                    Text(
                        text = item.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { shareMediaUri(context, item.uri, item.mimeType) }) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = strings.shareFile,
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaGridTile(
    meta: PickedMediaMeta,
    badgeLabel: String,
    removeContentDescription: String,
    onOpen: () -> Unit,
    onRemove: () -> Unit
) {
    val context = LocalContext.current
    val thumb by produceState<ImageBitmap?>(initialValue = null, meta.uri, meta.isVideo) {
        value = withContext(Dispatchers.IO) {
            if (meta.isVideo) {
                extractVideoThumbnail(context, meta.uri)?.asImageBitmap()
            } else {
                decodeSampledImage(context, meta.uri, maxDim = 512)?.asImageBitmap()
            }
        }
    }

    Card(
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clickable(onClick = onOpen)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            thumb?.let { bmp ->
                Image(
                    bitmap = bmp,
                    contentDescription = meta.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (meta.isVideo) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .align(Alignment.Center)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.6f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Videocam,
                        contentDescription = badgeLabel,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Surface(
                color = Color.Black.copy(alpha = 0.65f),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp)
            ) {
                Text(
                    text = badgeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.align(Alignment.TopEnd)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.6f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = removeContentDescription,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

private fun tryPersistReadPermission(context: Context, uri: Uri) {
    try {
        context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION
        )
    } catch (_: Exception) {
        // Photo Picker URIs may grant temporary session access on some API levels
    }
}

private fun resolveMediaMeta(context: Context, uriString: String): PickedMediaMeta {
    val uri = Uri.parse(uriString)
    val mime = try {
        context.contentResolver.getType(uri).orEmpty()
    } catch (_: Exception) {
        ""
    }
    val name = try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    } catch (_: Exception) {
        null
    } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Media"
    val isVideo = mime.startsWith("video/") ||
        name.lowercase().endsWith(".mp4") ||
        name.lowercase().endsWith(".mkv") ||
        name.lowercase().endsWith(".webm")
    return PickedMediaMeta(
        uri = uri,
        displayName = name,
        mimeType = mime.ifBlank { if (isVideo) "video/*" else "*/*" },
        isVideo = isVideo
    )
}

private fun decodeSampledImage(context: Context, uri: Uri, maxDim: Int): Bitmap? = try {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
        sample *= 2
    }
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
} catch (_: Exception) {
    null
}

private fun extractVideoThumbnail(context: Context, uri: Uri): Bitmap? = try {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, uri)
        retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
    } finally {
        retriever.release()
    }
} catch (_: Exception) {
    null
}

private fun shareMediaUri(context: Context, uri: Uri, mimeType: String) {
    try {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType.ifBlank { "*/*" }
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, null))
    } catch (_: Exception) {
    }
}

private fun formatDurationMs(ms: Int): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val min = totalSec / 60
    val sec = totalSec % 60
    return "%d:%02d".format(min, sec)
}
