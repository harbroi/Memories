package dev.harbroi.memories.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.location.Geocoder
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import androidx.annotation.OptIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.tan
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import dev.harbroi.memories.telegram.LocalMediaItem
import dev.harbroi.memories.telegram.TelegramDataSource
import dev.harbroi.memories.telegram.TelegramFileItem
import dev.harbroi.memories.telegram.TelegramService
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface MediaPreviewTarget {
    data class Cloud(val item: TelegramFileItem) : MediaPreviewTarget
    data class Local(val item: LocalMediaItem) : MediaPreviewTarget
}

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaViewerScreen(
    target: MediaPreviewTarget,
    service: TelegramService,
    isLocked: Boolean,
    uploadProgress: Float? = null,
    localFallbackUri: String? = null,
    initialThumbnailPath: String? = null,
    onBack: () -> Unit,
    onToggleLock: () -> Unit,
    onDelete: () -> Unit,
    onDownload: (() -> Unit)? = null,
    onUploadLocal: ((LocalMediaItem) -> Unit)? = null,
    onToggleFavorite: (() -> Unit)? = null,
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    isStoryMode: Boolean = false,
    storyCount: Int = 0,
    storyIndex: Int = 0
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val title = when (target) {
        is MediaPreviewTarget.Cloud -> target.item.name
        is MediaPreviewTarget.Local -> target.item.displayName
    }
    val isVideo = when (target) {
        is MediaPreviewTarget.Cloud -> target.item.isVideo
        is MediaPreviewTarget.Local -> target.item.isVideo
    }

    var showInfoSheet by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showLockConfirm by remember { mutableStateOf(false) }
    var showOptionsMenu by remember { mutableStateOf(false) }
    var dragOffsetX by remember(target) { mutableFloatStateOf(0f) }
    var imageScale by remember(target) { mutableFloatStateOf(1f) }
    var panOffset by remember(target) { mutableStateOf(Offset.Zero) }
    var localImagePath by remember(target) { mutableStateOf<String?>(null) }
    var downloadedThumbPath by remember(target) { mutableStateOf<String?>(null) }
    var fullImageLoaded by remember(target) { mutableStateOf(false) }
    var isLoadingImage by remember(target) {
        mutableStateOf(target is MediaPreviewTarget.Cloud && target.item.isImage)
    }

    if (target is MediaPreviewTarget.Cloud && target.item.isImage) {
        val thumbFileId = target.item.thumbnailFileId
        if (initialThumbnailPath == null && thumbFileId != null) {
            LaunchedEffect(thumbFileId) {
                downloadedThumbPath = service.downloadFileSync(thumbFileId, priority = 32)
            }
        }
        LaunchedEffect(target.item.fileId) {
            isLoadingImage = true
            localImagePath = service.downloadFileSync(target.item.fileId, priority = 32)
            isLoadingImage = false
        }
    }

    var isStoryPaused by remember { mutableStateOf(false) }
    var storyProgress by remember(target) { mutableFloatStateOf(0f) }

    if (isStoryMode && !isVideo) {
        LaunchedEffect(target, isStoryPaused, isLoadingImage) {
            if (!isStoryPaused && !isLoadingImage) {
                val totalDurationMs = 5000L
                val stepMs = 50L
                val startProgress = storyProgress
                val remainingMs = ((1f - startProgress) * totalDurationMs).toLong().coerceAtLeast(0L)
                val steps = (remainingMs / stepMs).toInt().coerceAtLeast(1)
                for (i in 1..steps) {
                    kotlinx.coroutines.delay(stepMs)
                    storyProgress = (startProgress + (1f - startProgress) * (i.toFloat() / steps)).coerceIn(0f, 1f)
                }
                storyProgress = 1f
                (onNext ?: onBack).invoke()
            }
        }
    }

    Scaffold(
        containerColor = Color.Black,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.6f))
                    .statusBarsPadding()
            ) {
                if (isStoryMode && storyCount > 0) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for (i in 0 until storyCount) {
                            val progress = when {
                                i < storyIndex -> 1f
                                i == storyIndex -> storyProgress
                                else -> 0f
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(Color.White.copy(alpha = 0.3f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .height(3.dp)
                                        .fillMaxWidth(progress)
                                        .background(Color.White)
                                )
                            }
                        }
                    }
                }
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        titleContentColor = Color.White,
                        navigationIconContentColor = Color.White,
                        actionIconContentColor = Color.White
                    ),
                title = {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (isStoryMode) {
                        TextButton(onClick = { isStoryPaused = !isStoryPaused }) {
                            Text(
                                text = if (isStoryPaused) "Paused" else "Pause",
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                    IconButton(onClick = {
                        scope.launch {
                            val shareUri: Uri? = when (target) {
                                is MediaPreviewTarget.Local -> Uri.parse(target.item.uriString)
                                is MediaPreviewTarget.Cloud -> {
                                    val path = localImagePath ?: service.downloadFileSync(target.item.fileId, priority = 32)
                                    path?.let {
                                        FileProvider.getUriForFile(
                                            context,
                                            "${context.packageName}.fileprovider",
                                            File(it)
                                        )
                                    }
                                }
                            }
                            if (shareUri != null) {
                                val mime = when (target) {
                                    is MediaPreviewTarget.Local -> target.item.mimeType
                                    is MediaPreviewTarget.Cloud -> target.item.mimeType
                                }
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = mime
                                    putExtra(Intent.EXTRA_STREAM, shareUri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(intent, "Share"))
                            }
                        }
                    }) {
                        Icon(Icons.Default.Share, contentDescription = "Share")
                    }
                    IconButton(onClick = { showInfoSheet = true }) {
                        Icon(Icons.Default.Info, contentDescription = "Media Info")
                    }
                    IconButton(onClick = { showOptionsMenu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "More options")
                    }
                    DropdownMenu(
                        expanded = showOptionsMenu,
                        onDismissRequest = { showOptionsMenu = false }
                    ) {
                        when (target) {
                            is MediaPreviewTarget.Cloud -> {
                                if (onToggleFavorite != null) {
                                    DropdownMenuItem(
                                        text = { Text(if (target.item.isFavorite) "Unfavorite" else "Favorite") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (target.item.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                                                contentDescription = null
                                            )
                                        },
                                        onClick = {
                                            showOptionsMenu = false
                                            onToggleFavorite()
                                        }
                                    )
                                }
                                if (onDownload != null) {
                                    DropdownMenuItem(
                                        text = { Text("Download") },
                                        leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) },
                                        onClick = {
                                            showOptionsMenu = false
                                            onDownload()
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(if (isLocked) "Unlock" else "Move to Locked") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (isLocked) Icons.Default.LockOpen else Icons.Default.Lock,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {
                                        showOptionsMenu = false
                                        showLockConfirm = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Delete") },
                                    leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                                    onClick = {
                                        showOptionsMenu = false
                                        showDeleteConfirm = true
                                    }
                                )
                            }
                            is MediaPreviewTarget.Local -> {
                                if (onUploadLocal != null && uploadProgress == null) {
                                    DropdownMenuItem(
                                        text = { Text("Back up now") },
                                        leadingIcon = { Icon(Icons.Default.CloudUpload, contentDescription = null) },
                                        onClick = {
                                            showOptionsMenu = false
                                            onUploadLocal(target.item)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .padding(padding)
                .pointerInput(target, onPrevious, onNext) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        var totalDx = 0f
                        var totalDy = 0f
                        var lastX = down.position.x
                        var lastY = down.position.y
                        var triggered = false
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val active = event.changes.filter { it.pressed }
                            if (active.size == 1 && !triggered) {
                                val currentX = active.first().position.x
                                val currentY = active.first().position.y
                                totalDx += (currentX - lastX)
                                totalDy += (currentY - lastY)
                                lastX = currentX
                                lastY = currentY
                                if (totalDy < -90f && kotlin.math.abs(totalDy) > kotlin.math.abs(totalDx) && imageScale <= 1.05f) {
                                    dragOffsetX = 0f
                                    showInfoSheet = true
                                    triggered = true
                                } else if (imageScale <= 1.05f && kotlin.math.abs(totalDx) > kotlin.math.abs(totalDy)) {
                                    dragOffsetX = totalDx
                                    if (totalDx < -140f && onNext != null) {
                                        dragOffsetX = 0f
                                        onNext.invoke()
                                        triggered = true
                                    } else if (totalDx > 140f && onPrevious != null) {
                                        dragOffsetX = 0f
                                        onPrevious.invoke()
                                        triggered = true
                                    }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                        dragOffsetX = 0f
                    }
                }
                .graphicsLayer { translationX = dragOffsetX },
            contentAlignment = Alignment.Center
        ) {
            if (isVideo) {
                val player = remember(target) {
                    ExoPlayer.Builder(context).build().apply {
                        when (target) {
                            is MediaPreviewTarget.Cloud -> {
                                val factory = TelegramDataSource.Factory(service, target.item.fileId, target.item.size)
                                val mediaSource = ProgressiveMediaSource.Factory(factory)
                                    .createMediaSource(MediaItem.fromUri(Uri.parse("telegram://${target.item.fileId}")))
                                setMediaSource(mediaSource)
                            }
                            is MediaPreviewTarget.Local -> {
                                setMediaItem(MediaItem.fromUri(Uri.parse(target.item.uriString)))
                            }
                        }
                        prepare()
                        playWhenReady = true
                    }
                }
                DisposableEffect(player) {
                    onDispose { player.release() }
                }
                LaunchedEffect(uploadProgress, player) {
                    if (uploadProgress != null) {
                        player.pause()
                    } else {
                        player.play()
                    }
                }
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            this.player = player
                            useController = true
                        }
                    },
                    update = { view ->
                        view.player = player
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                val thumbModel: Any? = when (target) {
                    is MediaPreviewTarget.Cloud -> (initialThumbnailPath ?: downloadedThumbPath)?.let { File(it) }
                        ?: if (isStoryMode) localFallbackUri?.let { Uri.parse(it) } else null
                    is MediaPreviewTarget.Local -> null
                }
                val fullModel: Any? = when (target) {
                    is MediaPreviewTarget.Cloud -> localImagePath?.let { File(it) }
                    is MediaPreviewTarget.Local -> Uri.parse(target.item.uriString)
                }
                val hasVisual = thumbModel != null || fullModel != null
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(target) {
                            detectTapGestures(
                                onTap = { offset ->
                                    if (isStoryMode && imageScale <= 1.05f) {
                                        if (offset.x < size.width * 0.35f) {
                                            onPrevious?.invoke()
                                        } else {
                                            (onNext ?: onBack).invoke()
                                        }
                                    }
                                },
                                onDoubleTap = {
                                    if (imageScale > 1.05f) {
                                        imageScale = 1f
                                        panOffset = Offset.Zero
                                    } else {
                                        imageScale = 2.5f
                                    }
                                }
                            )
                        }
                        .pointerInput(target) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val newScale = (imageScale * zoom).coerceIn(1f, 4f)
                                imageScale = newScale
                                panOffset = if (newScale > 1.05f) {
                                    panOffset + pan
                                } else {
                                    Offset.Zero
                                }
                            }
                        }
                        .graphicsLayer(
                            scaleX = imageScale,
                            scaleY = imageScale,
                            translationX = panOffset.x,
                            translationY = panOffset.y
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (thumbModel != null && !fullImageLoaded) {
                        AsyncImage(
                            model = thumbModel,
                            contentDescription = title,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    if (fullModel != null) {
                        AsyncImage(
                            model = fullModel,
                            contentDescription = title,
                            contentScale = ContentScale.Fit,
                            onSuccess = { fullImageLoaded = true },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                if (isLoadingImage) {
                    CircularProgressIndicator(color = Color.White)
                } else if (!hasVisual) {
                    Text("Unable to load image", color = Color.White)
                }
            }

            if (uploadProgress != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        progress = { uploadProgress },
                        color = Color.White
                    )
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete media?") },
            text = { Text("This will permanently delete \"$title\" from Telegram.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDelete()
                }) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showLockConfirm) {
        AlertDialog(
            onDismissRequest = { showLockConfirm = false },
            title = { Text(if (isLocked) "Unlock media?" else "Move to Locked?") },
            text = {
                Text(
                    if (isLocked) "\"$title\" will be moved back to Photos."
                    else "\"$title\" will be hidden from Photos and moved to Locked."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showLockConfirm = false
                    onToggleLock()
                }) {
                    Text(if (isLocked) "Unlock" else "Move")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLockConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showInfoSheet) {
        ModalBottomSheet(onDismissRequest = { showInfoSheet = false }) {
            MediaInfoSheetContent(
                target = target,
                localImagePath = localImagePath,
                localFallbackUri = localFallbackUri
            )
        }
    }
}

@Composable
private fun MediaInfoSheetContent(
    target: MediaPreviewTarget,
    localImagePath: String?,
    localFallbackUri: String? = null
) {
    val dateFormat = remember { SimpleDateFormat("EEE, MMM d, yyyy 'at' h:mm a", Locale.getDefault()) }
    val name = when (target) {
        is MediaPreviewTarget.Cloud -> target.item.name
        is MediaPreviewTarget.Local -> target.item.displayName
    }
    val mimeType = when (target) {
        is MediaPreviewTarget.Cloud -> target.item.mimeType
        is MediaPreviewTarget.Local -> target.item.mimeType
    }
    val sizeBytes = when (target) {
        is MediaPreviewTarget.Cloud -> target.item.size
        is MediaPreviewTarget.Local -> target.item.size
    }
    val context = LocalContext.current
    val exifInfo = remember(localImagePath, localFallbackUri, target) {
        try {
            if (target is MediaPreviewTarget.Local && target.item.isVideo ||
                target is MediaPreviewTarget.Cloud && target.item.isVideo
            ) {
                val retriever = MediaMetadataRetriever()
                try {
                    val uriStr = (target as? MediaPreviewTarget.Local)?.item?.uriString ?: localFallbackUri
                    if (localImagePath != null) {
                        retriever.setDataSource(localImagePath)
                    } else if (uriStr != null) {
                        val rawUri = Uri.parse(uriStr)
                        val videoUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            try {
                                MediaStore.setRequireOriginal(rawUri)
                            } catch (_: Exception) {
                                rawUri
                            }
                        } else rawUri
                        retriever.setDataSource(context, videoUri)
                    }
                    val locStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION)
                    val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                    val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                    val resolution = if (w > 0 && h > 0) "${w} × ${h}" else null
                    val location = parseIso6709Location(locStr)
                    Triple(null, resolution to null, location)
                } finally {
                    try {
                        retriever.release()
                    } catch (_: Exception) {
                    }
                }
            } else {
                val exif = when {
                    localImagePath != null -> ExifInterface(localImagePath)
                    target is MediaPreviewTarget.Local -> {
                        val rawUri = Uri.parse(target.item.uriString)
                        val exifUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            try {
                                MediaStore.setRequireOriginal(rawUri)
                            } catch (_: Exception) {
                                rawUri
                            }
                        } else rawUri
                        context.contentResolver.openInputStream(exifUri)?.use {
                            ExifInterface(it)
                        }
                    }
                    else -> null
                }
                if (exif != null) {
                    val rawDate = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                        ?: exif.getAttribute(ExifInterface.TAG_DATETIME_DIGITIZED)
                        ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
                    val parsedDate = if (!rawDate.isNullOrBlank()) {
                        SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).parse(rawDate)?.time
                    } else null

                    val width = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0)
                    val height = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0)
                    val resolution = if (width > 0 && height > 0) "${width} × ${height}" else null

                    val make = exif.getAttribute(ExifInterface.TAG_MAKE)?.trim().orEmpty()
                    val model = exif.getAttribute(ExifInterface.TAG_MODEL)?.trim().orEmpty()
                    val camera = listOf(make, model).filter { it.isNotEmpty() }.distinct().joinToString(" ").ifEmpty { null }

                    val latLong = FloatArray(2)
                    @Suppress("DEPRECATION")
                    val hasLoc = exif.getLatLong(latLong)
                    val location = if (hasLoc && (latLong[0] != 0f || latLong[1] != 0f)) {
                        latLong[0].toDouble() to latLong[1].toDouble()
                    } else null

                    Triple(parsedDate, resolution to camera, location)
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }
    val dateMillis = exifInfo?.first ?: when (target) {
        is MediaPreviewTarget.Cloud -> target.item.dateMillis
        is MediaPreviewTarget.Local -> target.item.dateTakenMillis
    }
    val resolution = exifInfo?.second?.first
    val camera = exifInfo?.second?.second
    val location = exifInfo?.third
    val status = when (target) {
        is MediaPreviewTarget.Cloud -> "Backed up"
        is MediaPreviewTarget.Local -> if (target.item.isUploaded) "Backed up" else "Local only"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Media Information", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        HorizontalDivider()
        InfoRow("Name", name)
        InfoRow("Creation Date", dateFormat.format(Date(dateMillis)))
        if (target is MediaPreviewTarget.Cloud) {
            InfoRow("Uploaded Date", dateFormat.format(Date(target.item.uploadedDateMillis)))
        }
        if (resolution != null) {
            InfoRow("Resolution", resolution)
        }
        if (camera != null) {
            InfoRow("Camera", camera)
        }
        if (location != null) {
            val locationName by produceState<String?>(initialValue = null, location) {
                value = withContext(Dispatchers.IO) {
                    try {
                        @Suppress("DEPRECATION")
                        val addresses = Geocoder(context, Locale.getDefault())
                            .getFromLocation(location.first, location.second, 1)
                        val addr = addresses?.firstOrNull()
                        if (addr != null) {
                            listOfNotNull(addr.locality, addr.adminArea, addr.countryName)
                                .distinct()
                                .joinToString(", ")
                                .ifBlank { null }
                        } else null
                    } catch (_: Exception) {
                        null
                    }
                }
            }
            val openInMaps = {
                val mapUri = Uri.parse("https://maps.google.com/?q=${location.first},${location.second}")
                context.startActivity(Intent(Intent.ACTION_VIEW, mapUri))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Location",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = locationName ?: String.format(Locale.US, "%.5f, %.5f", location.first, location.second),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    IconButton(onClick = openInMaps) {
                        Icon(Icons.Default.LocationOn, contentDescription = "Open in Maps")
                    }
                }
            }
            LocationMiniMap(
                latitude = location.first,
                longitude = location.second,
                onClick = openInMaps
            )
        }
        InfoRow("Size", formatFileSize(sizeBytes))
        InfoRow("MIME Type", mimeType)
        val isBackedUp = target is MediaPreviewTarget.Cloud ||
            (target is MediaPreviewTarget.Local && target.item.isUploaded)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Status",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (isBackedUp) Icons.Default.CloudDone else Icons.Default.CloudOff,
                    contentDescription = if (isBackedUp) "Backed up" else "Not backed up",
                    tint = if (isBackedUp) Color(0xFF81C784) else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 6.dp)
                )
                Text(
                    text = status,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
    }
}

private fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "Unknown"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(Locale.getDefault(), "%.2f GB", gb)
        mb >= 1.0 -> String.format(Locale.getDefault(), "%.2f MB", mb)
        kb >= 1.0 -> String.format(Locale.getDefault(), "%.1f KB", kb)
        else -> "$bytes B"
    }
}

private fun parseIso6709Location(raw: String?): Pair<Double, Double>? {
    if (raw.isNullOrBlank()) return null
    val match = Regex("""([+-]\d+(?:\.\d+)?)([+-]\d+(?:\.\d+)?)""").find(raw) ?: return null
    val lat = match.groupValues[1].toDoubleOrNull() ?: return null
    val lng = match.groupValues[2].toDoubleOrNull() ?: return null
    if (lat == 0.0 && lng == 0.0) return null
    return lat to lng
}

private val miniMapCache = LruCache<String, Bitmap>(16)

@Composable
private fun LocationMiniMap(
    latitude: Double,
    longitude: Double,
    onClick: () -> Unit
) {
    val cacheKey = remember(latitude, longitude) {
        String.format(Locale.US, "%.4f,%.4f", latitude, longitude)
    }
    var isLoading by remember(cacheKey) { mutableStateOf(miniMapCache.get(cacheKey) == null) }
    val mapBitmap by produceState<Bitmap?>(initialValue = miniMapCache.get(cacheKey), cacheKey) {
        val cached = miniMapCache.get(cacheKey)
        if (cached != null) {
            value = cached
            isLoading = false
            return@produceState
        }
        isLoading = true
        val loaded = withContext(Dispatchers.IO) {
            fetchOsmMiniMapBitmap(latitude, longitude)
        }
        if (loaded != null) {
            miniMapCache.put(cacheKey, loaded)
        }
        value = loaded
        isLoading = false
    }

    if (!isLoading && mapBitmap == null) return

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (mapBitmap != null) {
            Image(
                bitmap = mapBitmap!!.asImageBitmap(),
                contentDescription = "Capture location map",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Icon(
                imageVector = Icons.Default.LocationOn,
                contentDescription = null,
                tint = Color(0xFFE53935),
                modifier = Modifier
                    .size(34.dp)
                    .offset(y = (-14).dp)
            )
        } else {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
        }
    }
}

private suspend fun fetchOsmMiniMapBitmap(
    latitude: Double,
    longitude: Double,
    zoom: Int = 15,
    widthPx: Int = 640,
    heightPx: Int = 320
): Bitmap? = coroutineScope {
    try {
        val clampedLat = latitude.coerceIn(-85.0511, 85.0511)
        val nInt = 1 shl zoom
        val n = nInt.toDouble()
        val xExact = (longitude + 180.0) / 360.0 * n
        val latRad = Math.toRadians(clampedLat)
        val yExact = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n

        val centerTileX = floor(xExact).toInt()
        val centerTileY = floor(yExact).toInt()
        val offsetX = ((xExact - centerTileX) * 256.0).toFloat()
        val offsetY = ((yExact - centerTileY) * 256.0).toFloat()

        val halfW = widthPx / 2f
        val halfH = heightPx / 2f

        val tileRequests = mutableListOf<Triple<Int, Int, Pair<Float, Float>>>()
        for (dx in -2..2) {
            for (dy in -1..1) {
                val left = halfW - offsetX + dx * 256f
                val top = halfH - offsetY + dy * 256f
                if (left < widthPx && left + 256f > 0f && top < heightPx && top + 256f > 0f) {
                    val tx = ((centerTileX + dx) % nInt + nInt) % nInt
                    val ty = centerTileY + dy
                    if (ty in 0 until nInt) {
                        tileRequests.add(Triple(tx, ty, left to top))
                    }
                }
            }
        }

        val tiles = tileRequests.map { (tx, ty, pos) ->
            async(Dispatchers.IO) {
                val bmp = downloadOsmTile(zoom, tx, ty)
                bmp to pos
            }
        }.awaitAll()

        if (tiles.all { it.first == null }) return@coroutineScope null

        val output = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(0xFFEAEAEA.toInt())
        for ((tileBmp, pos) in tiles) {
            if (tileBmp != null) {
                canvas.drawBitmap(tileBmp, pos.first, pos.second, null)
                tileBmp.recycle()
            }
        }
        output
    } catch (_: Exception) {
        null
    }
}

private fun downloadOsmTile(zoom: Int, x: Int, y: Int): Bitmap? {
    var conn: HttpURLConnection? = null
    return try {
        val url = URL("https://tile.openstreetmap.org/$zoom/$x/$y.png")
        conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("User-Agent", "MemoriesAndroid/1.0 (https://github.com/harbroi/Memories)")
            doInput = true
        }
        if (conn.responseCode == HttpURLConnection.HTTP_OK) {
            conn.inputStream.use { BitmapFactory.decodeStream(it) }
        } else {
            null
        }
    } catch (_: Exception) {
        null
    } finally {
        conn?.disconnect()
    }
}
