package dev.harbroi.memories.ui

import android.graphics.Bitmap
import android.location.Geocoder
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDecay
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as lazyItems
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PhotoAlbum
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayCircleFilled
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import dev.harbroi.memories.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.harbroi.memories.telegram.LocalMediaItem
import dev.harbroi.memories.telegram.SidebarSection
import dev.harbroi.memories.telegram.TelegramFileItem
import dev.harbroi.memories.telegram.TelegramService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private sealed interface GalleryEntry {
    data class Cloud(val item: TelegramFileItem) : GalleryEntry {
        val dateMillis: Long get() = item.dateMillis
        val isVideo: Boolean get() = item.isVideo
        val isBackedUp: Boolean get() = true
    }

    data class Local(val item: LocalMediaItem) : GalleryEntry {
        val dateMillis: Long get() = item.dateTakenMillis
        val isVideo: Boolean get() = item.isVideo
        val isBackedUp: Boolean get() = item.isUploaded
    }
}

private sealed interface TimelineGridItem {
    data class MonthHeader(val title: String) : TimelineGridItem
    data class DayHeader(
        val title: String,
        val cloudMessageIds: List<Long>,
        val entriesForDay: List<GalleryEntry> = emptyList()
    ) : TimelineGridItem
    data class MediaTile(val entry: GalleryEntry) : TimelineGridItem
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: MemoriesViewModel,
    onRequestBiometricUnlock: () -> Unit
) {
    val selectedSection by viewModel.selectedSection.collectAsState()
    val allCloudFiles by viewModel.allCloudFiles.collectAsState()
    val localCameraItems by viewModel.localCameraItems.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isSyncing by viewModel.isSyncing.collectAsState()
    val syncStatusText by viewModel.syncStatusText.collectAsState()
    val autoSyncEnabled by viewModel.autoSyncEnabled.collectAsState()
    val wifiOnlySync by viewModel.wifiOnlySync.collectAsState()
    val moveProgressText by viewModel.moveProgressText.collectAsState()
    val isDarkMode by viewModel.isDarkMode.collectAsState()
    val isLockedUnlocked by viewModel.isLockedFolderUnlocked.collectAsState()
    val thumbnailCache by viewModel.thumbnailCache.collectAsState()
    val userProfile by viewModel.userProfile.collectAsState()
    val gridColumns by viewModel.gridColumns.collectAsState()
    val uploadJobs by viewModel.uploadJobs.collectAsState()
    val uploadProgressByName by viewModel.uploadProgressByName.collectAsState()
    val queuedFileNames by viewModel.queuedFileNames.collectAsState()
    val availableUpdate by viewModel.availableUpdate.collectAsState()
    val isCheckingUpdate by viewModel.isCheckingUpdate.collectAsState()
    val updateDownloadProgress by viewModel.updateDownloadProgress.collectAsState()
    val updateStatusMessage by viewModel.updateStatusMessage.collectAsState()
    val hasActiveUploads = isSyncing || uploadJobs.any {
        it.state == dev.harbroi.memories.telegram.UploadState.ACTIVE ||
            it.state == dev.harbroi.memories.telegram.UploadState.QUEUED
    }

    val locationByName by viewModel.locationByName.collectAsState()
    val tripHighlights by viewModel.tripHighlights.collectAsState()

    var viewingTarget by remember { mutableStateOf<MediaPreviewTarget?>(null) }
    var customPreviewList by remember { mutableStateOf<List<MediaPreviewTarget>?>(null) }
    var selectedMessageIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showLockConfirmDialog by remember { mutableStateOf(false) }
    var showPhotosMoreMenu by remember { mutableStateOf(false) }
    var showLocationSearch by remember { mutableStateOf(false) }
    var locationSearchQuery by remember { mutableStateOf("") }
    var showJumpToDateDialog by remember { mutableStateOf(false) }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            val targetFolder = if (selectedSection == SidebarSection.LOCKED) {
                TelegramService.LOCKED_FOLDER_PATH
            } else {
                "/"
            }
            viewModel.uploadUris(uris, targetFolder)
        }
    }

    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()

    Box(modifier = Modifier.fillMaxSize()) {
        val isSelectionMode = selectedMessageIds.isNotEmpty()
        BackHandler(enabled = selectedSection != SidebarSection.PHOTOS && viewingTarget == null && !isSelectionMode) {
            viewModel.selectSection(SidebarSection.PHOTOS)
        }
        BackHandler(enabled = isSelectionMode) {
            selectedMessageIds = emptySet()
        }

        if (showDeleteConfirmDialog) {
            AlertDialog(
                onDismissRequest = { showDeleteConfirmDialog = false },
                title = { Text("Delete ${selectedMessageIds.size} item(s)?") },
                text = { Text("This will permanently delete the selected media from Telegram.") },
                confirmButton = {
                    TextButton(onClick = {
                        val toDelete = allCloudFiles.filter { it.messageId in selectedMessageIds }
                        viewModel.deleteFiles(toDelete)
                        selectedMessageIds = emptySet()
                        showDeleteConfirmDialog = false
                    }) {
                        Text("Delete")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteConfirmDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }

        if (showLockConfirmDialog) {
            val isUnlocking = selectedSection == SidebarSection.LOCKED
            AlertDialog(
                onDismissRequest = { showLockConfirmDialog = false },
                title = {
                    Text(
                        if (isUnlocking) "Unlock ${selectedMessageIds.size} item(s)?"
                        else "Move ${selectedMessageIds.size} item(s) to Locked?"
                    )
                },
                text = {
                    Text(
                        if (isUnlocking) "These items will be moved back to Photos."
                        else "These items will be hidden from Photos and moved to Locked."
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        val selectedItems = allCloudFiles.filter { it.messageId in selectedMessageIds }
                        if (isUnlocking) {
                            viewModel.removeFromLocked(selectedItems)
                        } else {
                            viewModel.moveToLocked(selectedItems)
                        }
                        selectedMessageIds = emptySet()
                        showLockConfirmDialog = false
                    }) {
                        Text(if (isUnlocking) "Unlock" else "Move")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showLockConfirmDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }

        if (availableUpdate != null) {
            val update = availableUpdate!!
            AlertDialog(
                onDismissRequest = {
                    if (updateDownloadProgress == null) {
                        viewModel.dismissUpdateDialog()
                    }
                },
                title = { Text("Update Available (v${update.versionName})") },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .verticalScroll(rememberScrollState())
                        ) {
                            if (update.releaseNotes.isNotBlank()) {
                                Text(
                                    text = formatReleaseNotes(update.releaseNotes),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            } else {
                                Text("A new version of Memories is available.")
                            }
                        }
                        if (updateDownloadProgress != null) {
                            LinearProgressIndicator(
                                progress = { updateDownloadProgress!! },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = "Downloading ${(updateDownloadProgress!! * 100).toInt()}%...",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = updateDownloadProgress == null,
                        onClick = { viewModel.downloadAndInstallUpdate(update) }
                    ) {
                        Text(if (updateDownloadProgress != null) "Downloading..." else "Download & Install")
                    }
                },
                dismissButton = {
                    if (updateDownloadProgress == null) {
                        TextButton(onClick = { viewModel.dismissUpdateDialog() }) {
                            Text("Later")
                        }
                    }
                }
            )
        }

        Scaffold(
            topBar = {
                if (isSelectionMode) {
                    TopAppBar(
                        title = { Text("${selectedMessageIds.size} selected") },
                        navigationIcon = {
                            IconButton(onClick = { selectedMessageIds = emptySet() }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear selection")
                            }
                        },
                        actions = {
                            IconButton(onClick = {
                                val visibleCloudIds = allCloudFiles
                                    .filter {
                                        if (selectedSection == SidebarSection.LOCKED) {
                                            it.folderPath == TelegramService.LOCKED_FOLDER_PATH
                                        } else {
                                            it.folderPath != TelegramService.LOCKED_FOLDER_PATH
                                        }
                                    }
                                    .map { it.messageId }
                                    .toSet()
                                selectedMessageIds = if (selectedMessageIds == visibleCloudIds) {
                                    emptySet()
                                } else {
                                    visibleCloudIds
                                }
                            }) {
                                Icon(Icons.Default.SelectAll, contentDescription = "Select All")
                            }
                            IconButton(onClick = { showLockConfirmDialog = true }) {
                                Icon(
                                    imageVector = if (selectedSection == SidebarSection.LOCKED) {
                                        Icons.Default.LockOpen
                                    } else {
                                        Icons.Default.Lock
                                    },
                                    contentDescription = if (selectedSection == SidebarSection.LOCKED) {
                                        "Unlock selected"
                                    } else {
                                        "Move to Locked"
                                    }
                                )
                            }
                            IconButton(onClick = {
                                val toDownload = allCloudFiles.filter { it.messageId in selectedMessageIds }
                                viewModel.downloadFiles(toDownload)
                                selectedMessageIds = emptySet()
                            }) {
                                Icon(Icons.Default.Download, contentDescription = "Download selected")
                            }
                            IconButton(onClick = { showDeleteConfirmDialog = true }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete selected")
                            }
                        }
                    )
                } else {
                    TopAppBar(
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.login_logo),
                                    contentDescription = "Memories",
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                )
                                if (selectedSection == SidebarSection.PHOTOS) {
                                    val backedUpCount = allCloudFiles.count {
                                        it.folderPath != TelegramService.LOCKED_FOLDER_PATH
                                    }
                                    val formatted = java.text.NumberFormat.getInstance().format(backedUpCount)
                                    Text("Photos ($formatted)")
                                } else {
                                    Text(selectedSection.label)
                                }
                            }
                        },
                        actions = {
                            if (selectedSection == SidebarSection.PHOTOS ||
                                (selectedSection == SidebarSection.LOCKED && isLockedUnlocked)
                            ) {
                                IconButton(onClick = { mediaPicker.launch(arrayOf("image/*", "video/*")) }) {
                                    Icon(Icons.Default.Add, contentDescription = "Upload Photo or Video")
                                }
                            }
                            if (selectedSection == SidebarSection.PHOTOS) {
                                if (hasActiveUploads) {
                                    IconButton(onClick = { viewModel.cancelUploads() }) {
                                        Icon(Icons.Default.Cancel, contentDescription = "Cancel upload")
                                    }
                                } else {
                                    IconButton(onClick = { viewModel.syncCameraFolder(ignoreDeleted = true) }) {
                                        Icon(Icons.Default.Backup, contentDescription = "Backup DCIM/Camera")
                                    }
                                }
                                IconButton(onClick = { showPhotosMoreMenu = true }) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "More options")
                                }
                                DropdownMenu(
                                    expanded = showPhotosMoreMenu,
                                    onDismissRequest = { showPhotosMoreMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Search by Location") },
                                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                        onClick = {
                                            showPhotosMoreMenu = false
                                            showLocationSearch = !showLocationSearch
                                            if (showLocationSearch) {
                                                viewModel.indexLocationsForSearch()
                                            } else {
                                                locationSearchQuery = ""
                                            }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Jump to Date") },
                                        leadingIcon = { Icon(Icons.Default.DateRange, contentDescription = null) },
                                        onClick = {
                                            showPhotosMoreMenu = false
                                            showJumpToDateDialog = true
                                        }
                                    )
                                }
                            }
                        }
                    )
                }
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                if (isSyncing || isLoading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                if (showLocationSearch && selectedSection == SidebarSection.PHOTOS) {
                    OutlinedTextField(
                        value = locationSearchQuery,
                        onValueChange = { locationSearchQuery = it },
                        placeholder = {
                            Text(
                                "Search location",
                                style = MaterialTheme.typography.bodySmall
                            )
                        },
                        textStyle = MaterialTheme.typography.bodySmall,
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        leadingIcon = {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    locationSearchQuery = ""
                                    showLocationSearch = false
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Close search",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
                if (!moveProgressText.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = moveProgressText!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
                if (!autoSyncEnabled && selectedSection == SidebarSection.PHOTOS) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.selectSection(SidebarSection.SETTINGS) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Auto-sync is off. Tap to enable in Settings",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                if (!syncStatusText.isNullOrBlank() && selectedSection == SidebarSection.PHOTOS) {
                    Text(
                        text = syncStatusText!!,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }

                when (selectedSection) {
                    SidebarSection.PHOTOS -> {
                        val cloudEntries = allCloudFiles
                            .filter { it.folderPath != TelegramService.LOCKED_FOLDER_PATH }
                            .map { GalleryEntry.Cloud(it) }
                        val allCloudNames = allCloudFiles.map { it.name.lowercase() }.toSet()
                        val localOnlyEntries = localCameraItems
                            .filter { !allCloudNames.contains(it.displayName.lowercase()) }
                            .map { GalleryEntry.Local(it) }

                        val combinedAll = (cloudEntries + localOnlyEntries).sortedByDescending {
                            when (it) {
                                is GalleryEntry.Cloud -> it.dateMillis
                                is GalleryEntry.Local -> it.dateMillis
                            }
                        }
                        val combined = if (locationSearchQuery.isBlank()) {
                            combinedAll
                        } else {
                            combinedAll.filter { entry ->
                                val name = when (entry) {
                                    is GalleryEntry.Cloud -> entry.item.name.lowercase()
                                    is GalleryEntry.Local -> entry.item.displayName.lowercase()
                                }
                                val loc = locationByName[name] ?: return@filter false
                                matchesWildcard(loc, locationSearchQuery)
                            }
                        }
                        if (showJumpToDateDialog) {
                            val localDayFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
                            val utcDayFmt = remember {
                                SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                                    timeZone = java.util.TimeZone.getTimeZone("UTC")
                                }
                            }
                            val availableDays = remember(combinedAll) {
                                combinedAll.map { entry ->
                                    val millis = when (entry) {
                                        is GalleryEntry.Cloud -> entry.dateMillis
                                        is GalleryEntry.Local -> entry.dateMillis
                                    }
                                    localDayFmt.format(Date(millis))
                                }.toSet()
                            }
                            val datePickerState = rememberDatePickerState(
                                selectableDates = object : SelectableDates {
                                    override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                                        return utcDayFmt.format(Date(utcTimeMillis)) in availableDays
                                    }
                                }
                            )
                            DatePickerDialog(
                                onDismissRequest = { showJumpToDateDialog = false },
                                confirmButton = {
                                    TextButton(onClick = {
                                        val selectedMillis = datePickerState.selectedDateMillis
                                        showJumpToDateDialog = false
                                        if (selectedMillis != null && combined.isNotEmpty()) {
                                            val endOfDay = selectedMillis + 86_399_999L
                                            val timeline = buildTimelineItems(combined)
                                            val targetIdx = timeline.indexOfFirst { item ->
                                                item is TimelineGridItem.MediaTile && when (val e = item.entry) {
                                                    is GalleryEntry.Cloud -> e.dateMillis <= endOfDay
                                                    is GalleryEntry.Local -> e.dateMillis <= endOfDay
                                                }
                                            }.let { if (it >= 0) it else timeline.lastIndex }
                                            scope.launch {
                                                gridState.animateScrollToItem(targetIdx.coerceAtLeast(0))
                                            }
                                        }
                                    }) {
                                        Text("Jump")
                                    }
                                },
                                dismissButton = {
                                    TextButton(onClick = { showJumpToDateDialog = false }) {
                                        Text("Cancel")
                                    }
                                }
                            ) {
                                DatePicker(
                                    state = datePickerState,
                                    title = null,
                                    headline = null,
                                    showModeToggle = false
                                )
                            }
                        }
                        val localUriByName = remember(localCameraItems) {
                            localCameraItems.associate { it.displayName.lowercase() to it.uriString }
                        }
                        GooglePhotosTimelineGrid(
                            entries = combined,
                            columns = gridColumns,
                            onColumnsChanged = { viewModel.setGridColumns(it) },
                            thumbnailCache = thumbnailCache,
                            selectedMessageIds = selectedMessageIds,
                            uploadProgressByName = uploadProgressByName,
                            queuedFileNames = queuedFileNames,
                            localUriByName = localUriByName,
                            gridState = gridState,
                            isRefreshing = isLoading,
                            onRefresh = { viewModel.refreshAll() },
                            onToggleDaySelection = { dayIds ->
                                val allSelected = dayIds.all { it in selectedMessageIds }
                                selectedMessageIds = if (allSelected) {
                                    selectedMessageIds - dayIds.toSet()
                                } else {
                                    selectedMessageIds + dayIds
                                }
                            },
                            onRequestThumbnail = { viewModel.loadThumbnail(it) },
                            onClick = { entry ->
                                                        if (isSelectionMode && entry is GalleryEntry.Cloud) {
                                    val id = entry.item.messageId
                                    selectedMessageIds = if (id in selectedMessageIds) {
                                        selectedMessageIds - id
                                    } else {
                                        selectedMessageIds + id
                                    }
                                } else {
                                    viewingTarget = when (entry) {
                                        is GalleryEntry.Cloud -> MediaPreviewTarget.Cloud(entry.item)
                                        is GalleryEntry.Local -> MediaPreviewTarget.Local(entry.item)
                                    }
                                }
                            },
                            onLongClick = { entry ->
                                if (entry is GalleryEntry.Cloud) {
                                    val id = entry.item.messageId
                                    selectedMessageIds = selectedMessageIds + id
                                }
                            }
                        )
                    }

                    SidebarSection.MEMORIES -> {
                        val todayCal = Calendar.getInstance()
                        val currentYear = todayCal.get(Calendar.YEAR)
                        val memoriesByYearsAgo = remember(allCloudFiles, currentYear) {
                            val grouped = sortedMapOf<Int, MutableList<TelegramFileItem>>()
                            val nonLockedImages = allCloudFiles.filter {
                                it.folderPath != TelegramService.LOCKED_FOLDER_PATH && it.isImage
                            }
                            for (item in nonLockedImages) {
                                val itemCal = Calendar.getInstance().apply { timeInMillis = item.dateMillis }
                                val itemYear = itemCal.get(Calendar.YEAR)
                                val yearsAgo = currentYear - itemYear
                                if (yearsAgo >= 1) {
                                    val startCal = Calendar.getInstance().apply {
                                        set(Calendar.YEAR, itemYear)
                                        set(Calendar.MONTH, todayCal.get(Calendar.MONTH))
                                        set(Calendar.DAY_OF_MONTH, todayCal.get(Calendar.DAY_OF_MONTH))
                                        add(Calendar.DAY_OF_YEAR, -2)
                                        set(Calendar.HOUR_OF_DAY, 0)
                                        set(Calendar.MINUTE, 0)
                                        set(Calendar.SECOND, 0)
                                        set(Calendar.MILLISECOND, 0)
                                    }
                                    val endCal = Calendar.getInstance().apply {
                                        set(Calendar.YEAR, itemYear)
                                        set(Calendar.MONTH, todayCal.get(Calendar.MONTH))
                                        set(Calendar.DAY_OF_MONTH, todayCal.get(Calendar.DAY_OF_MONTH))
                                        set(Calendar.HOUR_OF_DAY, 23)
                                        set(Calendar.MINUTE, 59)
                                        set(Calendar.SECOND, 59)
                                        set(Calendar.MILLISECOND, 999)
                                    }
                                    if (item.dateMillis in startCal.timeInMillis..endCal.timeInMillis) {
                                        grouped.getOrPut(yearsAgo) { mutableListOf() }.add(item)
                                    }
                                }
                            }
                            grouped.mapValues { (_, list) -> list.sortedByDescending { it.dateMillis } }
                        }

                        val memoryFiles = remember(memoriesByYearsAgo) {
                            memoriesByYearsAgo.entries
                                .sortedBy { it.key }
                                .flatMap { it.value }
                                .map { GalleryEntry.Cloud(it) }
                        }

                        val favoriteFiles = remember(allCloudFiles) {
                            allCloudFiles.filter {
                                it.folderPath != TelegramService.LOCKED_FOLDER_PATH && it.isFavorite
                            }.sortedByDescending { it.dateMillis }
                        }

                        val bestOfTitle = remember(currentYear, todayCal.get(Calendar.MONTH)) {
                            if (todayCal.get(Calendar.MONTH) == Calendar.DECEMBER) {
                                "Year-in-Review $currentYear"
                            } else {
                                val prevMonthCal = (todayCal.clone() as Calendar).apply { add(Calendar.MONTH, -1) }
                                "Best of ${SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(prevMonthCal.time)}"
                            }
                        }
                        val bestOfFiles = remember(allCloudFiles, currentYear, todayCal.get(Calendar.MONTH)) {
                            val startCal = (todayCal.clone() as Calendar).apply {
                                if (get(Calendar.MONTH) == Calendar.DECEMBER) {
                                    set(Calendar.MONTH, Calendar.JANUARY)
                                    set(Calendar.DAY_OF_MONTH, 1)
                                } else {
                                    add(Calendar.MONTH, -1)
                                    set(Calendar.DAY_OF_MONTH, 1)
                                }
                                set(Calendar.HOUR_OF_DAY, 0)
                                set(Calendar.MINUTE, 0)
                                set(Calendar.SECOND, 0)
                                set(Calendar.MILLISECOND, 0)
                            }
                            val endCal = (todayCal.clone() as Calendar).apply {
                                if (get(Calendar.MONTH) != Calendar.DECEMBER) {
                                    add(Calendar.MONTH, -1)
                                    set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
                                }
                                set(Calendar.HOUR_OF_DAY, 23)
                                set(Calendar.MINUTE, 59)
                                set(Calendar.SECOND, 59)
                                set(Calendar.MILLISECOND, 999)
                            }
                            val candidates = allCloudFiles.filter {
                                it.folderPath != TelegramService.LOCKED_FOLDER_PATH &&
                                    it.isImage &&
                                    it.dateMillis in startCal.timeInMillis..endCal.timeInMillis
                            }
                            val favs = candidates.filter { it.isFavorite }.sortedByDescending { it.dateMillis }
                            val others = candidates.filter { !it.isFavorite }.shuffled()
                            (favs + others).take(12)
                        }

                        val recentHighlights = remember(allCloudFiles) {
                            val cutoff = System.currentTimeMillis() - 14L * 86_400_000L
                            val recent = allCloudFiles.filter {
                                it.folderPath != TelegramService.LOCKED_FOLDER_PATH &&
                                    it.isImage &&
                                    it.dateMillis >= cutoff
                            }.sortedBy { it.dateMillis }

                            val bursts = mutableListOf<MutableList<TelegramFileItem>>()
                            for (item in recent) {
                                val lastBurst = bursts.lastOrNull()
                                if (lastBurst == null || item.dateMillis - lastBurst.last().dateMillis > 30_000L) {
                                    bursts.add(mutableListOf(item))
                                } else {
                                    lastBurst.add(item)
                                }
                            }
                            bursts.map { burst ->
                                burst.maxWithOrNull(compareBy<TelegramFileItem> { it.isFavorite }.thenBy { it.size })!!
                            }.sortedByDescending { it.dateMillis }.take(12)
                        }

                        Column(modifier = Modifier.fillMaxSize()) {
                            if (recentHighlights.isNotEmpty()) {
                                Text(
                                    text = "Recent Highlights",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 4.dp)
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    lazyItems(recentHighlights, key = { "recent_${it.messageId}" }) { item ->
                                        val thumbId = item.thumbnailFileId ?: item.fileId
                                        val thumbPath = thumbnailCache[thumbId]
                                        LaunchedEffect(thumbId) {
                                            if (thumbPath == null) {
                                                viewModel.loadThumbnail(thumbId)
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(110.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                                .clickable {
                                                    customPreviewList = recentHighlights.map { MediaPreviewTarget.Cloud(it) }
                                                    viewingTarget = MediaPreviewTarget.Cloud(item)
                                                }
                                        ) {
                                            if (thumbPath != null) {
                                                AsyncImage(
                                                    model = File(thumbPath),
                                                    contentDescription = item.name,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (bestOfFiles.isNotEmpty()) {
                                Text(
                                    text = bestOfTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 4.dp)
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    lazyItems(bestOfFiles, key = { "best_${it.messageId}" }) { item ->
                                        val thumbId = item.thumbnailFileId ?: item.fileId
                                        val thumbPath = thumbnailCache[thumbId]
                                        LaunchedEffect(thumbId) {
                                            if (thumbPath == null) {
                                                viewModel.loadThumbnail(thumbId)
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(110.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                                .clickable {
                                                    customPreviewList = bestOfFiles.map { MediaPreviewTarget.Cloud(it) }
                                                    viewingTarget = MediaPreviewTarget.Cloud(item)
                                                }
                                        ) {
                                            if (thumbPath != null) {
                                                AsyncImage(
                                                    model = File(thumbPath),
                                                    contentDescription = item.name,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (tripHighlights.isNotEmpty()) {
                                Text(
                                    text = "Trips & Highlights",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 4.dp)
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    lazyItems(tripHighlights, key = { "trip_${it.coverItem.messageId}" }) { trip ->
                                        val thumbId = trip.coverItem.thumbnailFileId ?: trip.coverItem.fileId
                                        val thumbPath = thumbnailCache[thumbId]
                                        LaunchedEffect(thumbId) {
                                            if (thumbPath == null) {
                                                viewModel.loadThumbnail(thumbId)
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .width(180.dp)
                                                .height(130.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                                .clickable {
                                                    customPreviewList = trip.items.map { MediaPreviewTarget.Cloud(it) }
                                                    viewingTarget = MediaPreviewTarget.Cloud(trip.coverItem)
                                                }
                                        ) {
                                            if (thumbPath != null) {
                                                AsyncImage(
                                                    model = File(thumbPath),
                                                    contentDescription = trip.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(Color.Black.copy(alpha = 0.35f))
                                            )
                                            Column(
                                                modifier = Modifier
                                                    .align(Alignment.BottomStart)
                                                    .padding(10.dp)
                                            ) {
                                                Text(
                                                    text = trip.title,
                                                    color = Color.White,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 2
                                                )
                                                Text(
                                                    text = "${trip.items.size} photo(s)",
                                                    color = Color.White.copy(alpha = 0.85f),
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (favoriteFiles.isNotEmpty()) {
                                Text(
                                    text = "Favorites",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 4.dp)
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    lazyItems(favoriteFiles, key = { "fav_${it.messageId}" }) { fav ->
                                        val thumbId = fav.thumbnailFileId ?: fav.fileId
                                        val thumbPath = thumbnailCache[thumbId]
                                        LaunchedEffect(thumbId) {
                                            if (thumbPath == null) {
                                                viewModel.loadThumbnail(thumbId)
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(110.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                                .clickable {
                                                    customPreviewList = favoriteFiles.map { MediaPreviewTarget.Cloud(it) }
                                                    viewingTarget = MediaPreviewTarget.Cloud(fav)
                                                }
                                        ) {
                                            if (thumbPath != null) {
                                                AsyncImage(
                                                    model = File(thumbPath),
                                                    contentDescription = fav.name,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (memoriesByYearsAgo.isNotEmpty()) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    lazyItems(memoriesByYearsAgo.entries.toList(), key = { it.key }) { (yearsAgo, itemsForYear) ->
                                        val cover = itemsForYear.first()
                                        val thumbId = cover.thumbnailFileId ?: cover.fileId
                                        val thumbPath = thumbnailCache[thumbId]
                                        LaunchedEffect(thumbId) {
                                            if (thumbPath == null) {
                                                viewModel.loadThumbnail(thumbId)
                                            }
                                        }
                                        val label = if (yearsAgo == 1) "1 Year Ago" else "$yearsAgo Years Ago"
                                        Box(
                                            modifier = Modifier
                                                .width(136.dp)
                                                .height(180.dp)
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                                .clickable {
                                                    customPreviewList = itemsForYear.map { MediaPreviewTarget.Cloud(it) }
                                                    viewingTarget = MediaPreviewTarget.Cloud(cover)
                                                }
                                        ) {
                                            if (thumbPath != null) {
                                                AsyncImage(
                                                    model = File(thumbPath),
                                                    contentDescription = label,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(Color.Black.copy(alpha = 0.32f))
                                            )
                                            Column(
                                                modifier = Modifier
                                                    .align(Alignment.BottomStart)
                                                    .padding(10.dp)
                                            ) {
                                                Text(
                                                    text = label,
                                                    color = Color.White,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "${itemsForYear.size} photo(s)",
                                                    color = Color.White.copy(alpha = 0.85f),
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            GooglePhotosTimelineGrid(
                                entries = memoryFiles,
                                columns = gridColumns,
                                onColumnsChanged = { viewModel.setGridColumns(it) },
                                thumbnailCache = thumbnailCache,
                                selectedMessageIds = selectedMessageIds,
                                emptyMessage = "No memories",
                                onToggleDaySelection = { dayIds ->
                                    val allSelected = dayIds.all { it in selectedMessageIds }
                                    selectedMessageIds = if (allSelected) {
                                        selectedMessageIds - dayIds.toSet()
                                    } else {
                                        selectedMessageIds + dayIds
                                    }
                                },
                                onRequestThumbnail = { viewModel.loadThumbnail(it) },
                                onClick = { entry ->
                                    if (isSelectionMode && entry is GalleryEntry.Cloud) {
                                        val id = entry.item.messageId
                                        selectedMessageIds = if (id in selectedMessageIds) {
                                            selectedMessageIds - id
                                        } else {
                                            selectedMessageIds + id
                                        }
                                    } else {
                                        viewingTarget = when (entry) {
                                            is GalleryEntry.Cloud -> MediaPreviewTarget.Cloud(entry.item)
                                            is GalleryEntry.Local -> MediaPreviewTarget.Local(entry.item)
                                        }
                                    }
                                },
                                onLongClick = { entry ->
                                    if (entry is GalleryEntry.Cloud) {
                                        selectedMessageIds = selectedMessageIds + entry.item.messageId
                                    }
                                }
                            )
                        }
                    }

                        SidebarSection.ALBUM -> {
                    var showCreateAlbumNameDialog by remember { mutableStateOf(false) }
                    var pendingAlbumName by remember { mutableStateOf("") }
                    var isSelectingAlbumMedia by remember { mutableStateOf(false) }
                    var selectedAlbumMediaIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
                    var selectedAlbumFolder by remember { mutableStateOf<Pair<String, List<TelegramFileItem>>?>(null) }

                    val albumGroups = remember(allCloudFiles) {
                        allCloudFiles
                            .filter {
                                it.folderPath != TelegramService.LOCKED_FOLDER_PATH &&
                                    it.folderPath.isNotBlank() &&
                                    it.folderPath != "/"
                            }
                            .groupBy { it.folderPath }
                            .entries
                            .sortedBy { it.key }
                            .toList()
                    }
                    val allNonLockedMedia = remember(allCloudFiles) {
                        allCloudFiles.filter { it.folderPath != TelegramService.LOCKED_FOLDER_PATH }
                    }

                    if (isSelectingAlbumMedia) {
                        BackHandler {
                            isSelectingAlbumMedia = false
                            selectedAlbumMediaIds = emptySet()
                        }
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = {
                                        isSelectingAlbumMedia = false
                                        selectedAlbumMediaIds = emptySet()
                                    }) {
                                        Icon(Icons.Default.Close, contentDescription = "Cancel")
                                    }
                                    Column {
                                        Text(
                                            text = pendingAlbumName.trim(),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Select at least 2 photos (${selectedAlbumMediaIds.size} selected)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Button(
                                    enabled = selectedAlbumMediaIds.size >= 2,
                                    onClick = {
                                        val selected = allNonLockedMedia.filter { it.messageId in selectedAlbumMediaIds }
                                        viewModel.createAlbum(pendingAlbumName, selected)
                                        isSelectingAlbumMedia = false
                                        selectedAlbumMediaIds = emptySet()
                                        pendingAlbumName = ""
                                    }
                                ) {
                                    Text("Create Album")
                                }
                            }
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(3),
                                contentPadding = PaddingValues(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(allNonLockedMedia.size) { idx ->
                                    val item = allNonLockedMedia[idx]
                                    val isSelected = item.messageId in selectedAlbumMediaIds
                                    val thumbId = item.thumbnailFileId ?: item.fileId
                                    val thumbPath = thumbnailCache[thumbId]
                                    if (thumbPath == null) {
                                        LaunchedEffect(thumbId) {
                                            viewModel.loadThumbnail(thumbId)
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                            .clickable {
                                                selectedAlbumMediaIds = if (isSelected) {
                                                    selectedAlbumMediaIds - item.messageId
                                                } else {
                                                    selectedAlbumMediaIds + item.messageId
                                                }
                                            }
                                    ) {
                                        if (thumbPath != null) {
                                            AsyncImage(
                                                model = File(thumbPath),
                                                contentDescription = item.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                        if (isSelected) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                                            )
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = "Selected",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else if (selectedAlbumFolder != null) {
                        BackHandler { selectedAlbumFolder = null }
                        val (folderKey, folderItems) = selectedAlbumFolder!!
                        val folderTitle = if (folderKey == "/") "All Media" else folderKey.trimStart('/')
                        var showAlbumMenu by remember { mutableStateOf(false) }
                        var showDeleteAlbumConfirm by remember { mutableStateOf(false) }
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = { selectedAlbumFolder = null }) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                        contentDescription = "Back to Albums"
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = folderTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${folderItems.size} item${if (folderItems.size == 1) "" else "s"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (folderKey != "/") {
                                    Box {
                                        IconButton(onClick = { showAlbumMenu = true }) {
                                            Icon(Icons.Default.MoreVert, contentDescription = "Album options")
                                        }
                                        DropdownMenu(
                                            expanded = showAlbumMenu,
                                            onDismissRequest = { showAlbumMenu = false }
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("Delete Album") },
                                                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                                                onClick = {
                                                    showAlbumMenu = false
                                                    showDeleteAlbumConfirm = true
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                            if (showDeleteAlbumConfirm) {
                                AlertDialog(
                                    onDismissRequest = { showDeleteAlbumConfirm = false },
                                    title = { Text("Delete \"$folderTitle\"?") },
                                    text = { Text("The album will be removed, and its photos will remain in All Media.") },
                                    confirmButton = {
                                        TextButton(onClick = {
                                            showDeleteAlbumConfirm = false
                                            viewModel.deleteAlbum(folderItems)
                                            selectedAlbumFolder = null
                                        }) {
                                            Text("Delete")
                                        }
                                    },
                                    dismissButton = {
                                        TextButton(onClick = { showDeleteAlbumConfirm = false }) {
                                            Text("Cancel")
                                        }
                                    }
                                )
                            }
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(gridColumns),
                                contentPadding = PaddingValues(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(folderItems.size) { idx ->
                                    val item = folderItems[idx]
                                    val thumbId = item.thumbnailFileId ?: item.fileId
                                    val thumbPath = thumbnailCache[thumbId]
                                    if (thumbPath == null) {
                                        LaunchedEffect(thumbId) {
                                            viewModel.loadThumbnail(thumbId)
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                            .clickable {
                                                customPreviewList = folderItems.map { MediaPreviewTarget.Cloud(it) }
                                                viewingTarget = MediaPreviewTarget.Cloud(item)
                                            }
                                    ) {
                                        if (thumbPath != null) {
                                            AsyncImage(
                                                model = File(thumbPath),
                                                contentDescription = item.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            contentPadding = PaddingValues(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .clickable {
                                            pendingAlbumName = ""
                                            showCreateAlbumNameDialog = true
                                        }
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.Center,
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Add,
                                            contentDescription = "Create Album",
                                            modifier = Modifier.size(36.dp)
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "Create Album",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                            items(albumGroups.size) { index ->
                                val (folder, items) = albumGroups[index]
                                val cover = items.firstOrNull()
                                val thumbId = cover?.thumbnailFileId ?: cover?.fileId
                                val thumbPath = thumbId?.let { thumbnailCache[it] }
                                if (thumbId != null && thumbPath == null) {
                                    LaunchedEffect(thumbId) {
                                        viewModel.loadThumbnail(thumbId)
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .clickable {
                                            selectedAlbumFolder = folder to items
                                        }
                                ) {
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        if (thumbPath != null) {
                                            AsyncImage(
                                                model = File(thumbPath),
                                                contentDescription = folder,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .align(Alignment.BottomStart)
                                                .background(Color.Black.copy(alpha = 0.55f))
                                                .padding(10.dp)
                                        ) {
                                            Column {
                                                Text(
                                                    text = if (folder == "/") "All Media" else folder.trimStart('/'),
                                                    color = Color.White,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "${items.size} item${if (items.size == 1) "" else "s"}",
                                                    color = Color.White.copy(alpha = 0.8f),
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (showCreateAlbumNameDialog) {
                        AlertDialog(
                            onDismissRequest = { showCreateAlbumNameDialog = false },
                            title = { Text("Create Album") },
                            text = {
                                OutlinedTextField(
                                    value = pendingAlbumName,
                                    onValueChange = { pendingAlbumName = it },
                                    label = { Text("Album Name") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            },
                            confirmButton = {
                                TextButton(
                                    enabled = pendingAlbumName.trim().isNotEmpty(),
                                    onClick = {
                                        showCreateAlbumNameDialog = false
                                        selectedAlbumMediaIds = emptySet()
                                        isSelectingAlbumMedia = true
                                    }
                                ) {
                                    Text("Next")
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { showCreateAlbumNameDialog = false }) {
                                    Text("Cancel")
                                }
                            }
                        )
                    }
                }

                SidebarSection.LOCKED -> {
                        LaunchedEffect(selectedSection, isLockedUnlocked) {
                            if (!isLockedUnlocked) {
                                onRequestBiometricUnlock()
                            }
                        }
                        if (!isLockedUnlocked) {
                            BiometricLockScreen(
                                onUnlockClick = onRequestBiometricUnlock
                            )
                        } else {
                            val lockedEntries = allCloudFiles
                                .filter { it.folderPath == TelegramService.LOCKED_FOLDER_PATH }
                                .map { GalleryEntry.Cloud(it) }
                            GooglePhotosTimelineGrid(
                                entries = lockedEntries,
                                columns = gridColumns,
                                onColumnsChanged = { viewModel.setGridColumns(it) },
                                thumbnailCache = thumbnailCache,
                                selectedMessageIds = selectedMessageIds,
                                onToggleDaySelection = { dayIds ->
                                    val allSelected = dayIds.all { it in selectedMessageIds }
                                    selectedMessageIds = if (allSelected) {
                                        selectedMessageIds - dayIds.toSet()
                                    } else {
                                        selectedMessageIds + dayIds
                                    }
                                },
                                onRequestThumbnail = { viewModel.loadThumbnail(it) },
                                onClick = { entry ->
                                                                if (isSelectionMode && entry is GalleryEntry.Cloud) {
                                        val id = entry.item.messageId
                                        selectedMessageIds = if (id in selectedMessageIds) {
                                            selectedMessageIds - id
                                        } else {
                                            selectedMessageIds + id
                                        }
                                    } else {
                                        viewingTarget = when (entry) {
                                            is GalleryEntry.Cloud -> MediaPreviewTarget.Cloud(entry.item)
                                            is GalleryEntry.Local -> MediaPreviewTarget.Local(entry.item)
                                        }
                                    }
                                },
                                onLongClick = { entry ->
                                    if (entry is GalleryEntry.Cloud) {
                                        selectedMessageIds = selectedMessageIds + entry.item.messageId
                                    }
                                }
                            )
                        }
                    }

                    SidebarSection.SETTINGS -> {
                        SettingsScreen(
                            autoSyncEnabled = autoSyncEnabled,
                            onAutoSyncChanged = { viewModel.setAutoSyncEnabled(it) },
                            wifiOnlySync = wifiOnlySync,
                            onWifiOnlySyncChanged = { viewModel.setWifiOnlySync(it) },
                            isDarkMode = isDarkMode,
                            onDarkModeChanged = { viewModel.setDarkMode(it) },
                            isSyncing = isSyncing,
                            syncStatusText = syncStatusText,
                            onSyncNow = { viewModel.syncCameraFolder(ignoreDeleted = true) },
                            userName = userProfile.displayName,
                            onLogout = { viewModel.logout() }
                        )
                    }

                    SidebarSection.ABOUT -> {
                        AboutScreen(
                            isCheckingUpdate = isCheckingUpdate,
                            updateStatusMessage = updateStatusMessage,
                            onCheckForUpdates = { viewModel.checkForUpdates(manual = true) }
                        )
                    }
                }
            }
        }

        if (!isSelectionMode && viewingTarget == null) {
            FloatingBottomNavBar(
                selectedSection = selectedSection,
                onSelectSection = { viewModel.selectSection(it) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            )
        }

        if (viewingTarget != null) {
            BackHandler {
                viewingTarget = null
                customPreviewList = null
            }
            val rawTarget = viewingTarget!!
            val target = when (rawTarget) {
                is MediaPreviewTarget.Cloud -> {
                    val latest = allCloudFiles.find { it.messageId == rawTarget.item.messageId }
                    MediaPreviewTarget.Cloud(latest ?: rawTarget.item)
                }
                is MediaPreviewTarget.Local -> {
                    val cloudMatch = allCloudFiles.find {
                        it.name.equals(rawTarget.item.displayName, ignoreCase = true)
                    }
                    if (cloudMatch != null) {
                        MediaPreviewTarget.Cloud(cloudMatch)
                    } else {
                        val isBackedUpNow = localCameraItems.find { it.id == rawTarget.item.id }?.isUploaded == true
                        MediaPreviewTarget.Local(rawTarget.item.copy(isUploaded = isBackedUpNow))
                    }
                }
            }
            val cloudItem = (target as? MediaPreviewTarget.Cloud)?.item
            val localUploadProgress = if (target is MediaPreviewTarget.Local) {
                uploadProgressByName[target.item.displayName.lowercase()]
            } else null
            val localFallbackUri = if (target is MediaPreviewTarget.Cloud) {
                localCameraItems.find { it.displayName.equals(target.item.name, ignoreCase = true) }?.uriString
            } else null
            val currentPreviewList: List<MediaPreviewTarget> = customPreviewList ?: when (selectedSection) {
                SidebarSection.PHOTOS -> {
                    val cloudEntries = allCloudFiles
                        .filter { it.folderPath != TelegramService.LOCKED_FOLDER_PATH }
                        .map { GalleryEntry.Cloud(it) }
                    val allCloudNames = allCloudFiles.map { it.name.lowercase() }.toSet()
                    val localOnlyEntries = localCameraItems
                        .filter { !allCloudNames.contains(it.displayName.lowercase()) }
                        .map { GalleryEntry.Local(it) }
                    (cloudEntries + localOnlyEntries).sortedByDescending {
                        when (it) {
                            is GalleryEntry.Cloud -> it.dateMillis
                            is GalleryEntry.Local -> it.dateMillis
                        }
                    }.map {
                        when (it) {
                            is GalleryEntry.Cloud -> MediaPreviewTarget.Cloud(it.item)
                            is GalleryEntry.Local -> MediaPreviewTarget.Local(it.item)
                        }
                    }
                }
                SidebarSection.MEMORIES -> {
                    allCloudFiles
                        .filter { it.folderPath != TelegramService.LOCKED_FOLDER_PATH }
                        .map { MediaPreviewTarget.Cloud(it) }
                }
                SidebarSection.MEMORIES -> {
                    allCloudFiles
                        .filter { it.folderPath != TelegramService.LOCKED_FOLDER_PATH }
                        .map { MediaPreviewTarget.Cloud(it) }
                }
                SidebarSection.LOCKED -> {
                    allCloudFiles
                        .filter { it.folderPath == TelegramService.LOCKED_FOLDER_PATH }
                        .map { MediaPreviewTarget.Cloud(it) }
                }
                else -> emptyList()
            }
            val currentIdx = currentPreviewList.indexOfFirst {
                when {
                    it is MediaPreviewTarget.Cloud && target is MediaPreviewTarget.Cloud ->
                        it.item.messageId == target.item.messageId
                    it is MediaPreviewTarget.Local && target is MediaPreviewTarget.Local ->
                        it.item.id == target.item.id
                    else -> false
                }
            }
            val storyList = customPreviewList
            if (storyList != null) {
                LaunchedEffect(storyList) {
                    storyList.forEach { previewTarget ->
                        if (previewTarget is MediaPreviewTarget.Cloud) {
                            val tId = previewTarget.item.thumbnailFileId ?: previewTarget.item.fileId
                            if (thumbnailCache[tId] == null) {
                                viewModel.loadThumbnail(tId)
                            }
                        }
                    }
                }
            }
            val initialThumbPath = if (cloudItem != null) {
                val thumbId = cloudItem.thumbnailFileId ?: cloudItem.fileId
                thumbnailCache[thumbId]
            } else null
            MediaViewerScreen(
                target = target,
                service = viewModel.service,
                isLocked = cloudItem?.folderPath == TelegramService.LOCKED_FOLDER_PATH,
                uploadProgress = localUploadProgress,
                localFallbackUri = localFallbackUri,
                initialThumbnailPath = initialThumbPath,
                isStoryMode = customPreviewList != null && selectedSection == SidebarSection.MEMORIES,
                storyCount = customPreviewList?.size ?: 0,
                storyIndex = currentIdx.coerceAtLeast(0),
                onBack = {
                    viewingTarget = null
                    customPreviewList = null
                },
                onToggleLock = {
                    if (cloudItem != null) {
                        if (cloudItem.folderPath == TelegramService.LOCKED_FOLDER_PATH) {
                            viewModel.removeFromLocked(listOf(cloudItem))
                        } else {
                            viewModel.moveToLocked(listOf(cloudItem))
                        }
                    }
                    viewingTarget = null
                },
                onDelete = {
                    if (cloudItem != null) {
                        viewModel.deleteFiles(listOf(cloudItem))
                    }
                    viewingTarget = null
                },
                onDownload = {
                    if (cloudItem != null) {
                        viewModel.downloadFiles(listOf(cloudItem))
                    }
                },
                onUploadLocal = { local ->
                    viewModel.uploadUris(listOf(Uri.parse(local.uriString)), "/")
                },
                onToggleFavorite = if (cloudItem != null) {
                    { viewModel.toggleFavorite(cloudItem) }
                } else null,
                onPrevious = if (currentIdx > 0) {
                    { viewingTarget = currentPreviewList[currentIdx - 1] }
                } else null,
                onNext = if (currentIdx in 0 until currentPreviewList.lastIndex) {
                    { viewingTarget = currentPreviewList[currentIdx + 1] }
                } else null
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GooglePhotosTimelineGrid(
    entries: List<GalleryEntry>,
    columns: Int,
    onColumnsChanged: (Int) -> Unit,
    thumbnailCache: Map<Int, String>,
    selectedMessageIds: Set<Long>,
    uploadProgressByName: Map<String, Float> = emptyMap(),
    queuedFileNames: Set<String> = emptySet(),
    localUriByName: Map<String, String> = emptyMap(),
    gridState: LazyGridState = rememberLazyGridState(),
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    onToggleDaySelection: (List<Long>) -> Unit,
    emptyMessage: String = "No photos or videos yet",
    onRequestThumbnail: (Int) -> Unit,
    onClick: (GalleryEntry) -> Unit,
    onLongClick: (GalleryEntry) -> Unit
) {
    if (entries.isEmpty()) {
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = emptyMessage,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    val timelineItems = remember(entries) { buildTimelineItems(entries) }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(columns) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var zoomAcc = 1f
                    var currentCols = columns
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.count { it.pressed } >= 2) {
                            val zoom = event.calculateZoom()
                            if (zoom != 1f) {
                                zoomAcc *= zoom
                                if (zoomAcc < 0.8f && currentCols < 4) {
                                    currentCols++
                                    onColumnsChanged(currentCols)
                                    zoomAcc = 1f
                                } else if (zoomAcc > 1.25f && currentCols > 2) {
                                    currentCols--
                                    onColumnsChanged(currentCols)
                                    zoomAcc = 1f
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
    ) {
        val smoothFlingBehavior = remember {
            val decay = androidx.compose.animation.core.exponentialDecay<Float>(frictionMultiplier = 0.55f)
            object : androidx.compose.foundation.gestures.FlingBehavior {
                override suspend fun androidx.compose.foundation.gestures.ScrollScope.performFling(
                    initialVelocity: Float
                ): Float {
                    if (kotlin.math.abs(initialVelocity) <= 1f) return initialVelocity
                    var velocityLeft = initialVelocity
                    var lastValue = 0f
                    androidx.compose.animation.core.AnimationState(
                        initialValue = 0f,
                        initialVelocity = initialVelocity
                    ).animateDecay(decay) {
                        val delta = value - lastValue
                        val consumed = scrollBy(delta)
                        lastValue = value
                        velocityLeft = this.velocity
                        if (kotlin.math.abs(delta - consumed) > 0.5f) {
                            this.cancelAnimation()
                        }
                    }
                    return velocityLeft
                }
            }
        }
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(columns),
            flingBehavior = smoothFlingBehavior,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxSize()
        ) {
        items(
            items = timelineItems,
            key = { item ->
                when (item) {
                    is TimelineGridItem.MonthHeader -> "m_${item.title}"
                    is TimelineGridItem.DayHeader -> "d_${item.title}"
                    is TimelineGridItem.MediaTile -> when (val e = item.entry) {
                        is GalleryEntry.Cloud -> "c_${e.item.messageId}"
                        is GalleryEntry.Local -> "l_${e.item.id}"
                    }
                }
            },
            contentType = { item ->
                when (item) {
                    is TimelineGridItem.MonthHeader -> 0
                    is TimelineGridItem.DayHeader -> 1
                    is TimelineGridItem.MediaTile -> 2
                }
            },
            span = { item ->
                when (item) {
                    is TimelineGridItem.MonthHeader, is TimelineGridItem.DayHeader -> GridItemSpan(columns)
                    is TimelineGridItem.MediaTile -> GridItemSpan(1)
                }
            }
        ) { item ->
            when (item) {
                is TimelineGridItem.MonthHeader -> {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .animateItem()
                            .padding(start = 8.dp, top = 16.dp, bottom = 4.dp)
                    )
                }
                is TimelineGridItem.DayHeader -> {
                    val context = LocalContext.current
                    val dayLocations by produceState<String?>(
                        initialValue = null,
                        item.title,
                        item.entriesForDay.size,
                        thumbnailCache.size
                    ) {
                        value = withContext(Dispatchers.IO) {
                            val names = linkedSetOf<String>()
                            val geocoder = Geocoder(context, Locale.getDefault())
                            for (entry in item.entriesForDay) {
                                if (names.size >= 3) break
                                try {
                                    val exif = when (entry) {
                                        is GalleryEntry.Cloud -> {
                                            val localUri = localUriByName[entry.item.name.lowercase()]
                                            if (localUri != null) {
                                                val rawUri = Uri.parse(localUri)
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
                                            } else {
                                                val path = thumbnailCache[entry.item.fileId]
                                                    ?: entry.item.thumbnailFileId?.let { thumbnailCache[it] }
                                                path?.let { ExifInterface(it) }
                                            }
                                        }
                                        is GalleryEntry.Local -> {
                                            val rawUri = Uri.parse(entry.item.uriString)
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
                                    }
                                    if (exif != null) {
                                        val latLong = FloatArray(2)
                                        @Suppress("DEPRECATION")
                                        val hasLoc = exif.getLatLong(latLong)
                                        if (hasLoc && (latLong[0] != 0f || latLong[1] != 0f)) {
                                            @Suppress("DEPRECATION")
                                            val addr = geocoder.getFromLocation(
                                                latLong[0].toDouble(),
                                                latLong[1].toDouble(),
                                                1
                                            )?.firstOrNull()
                                            val city = addr?.locality ?: addr?.subAdminArea ?: addr?.adminArea
                                            if (!city.isNullOrBlank()) {
                                                names.add(city)
                                            }
                                        }
                                    }
                                } catch (_: Exception) {
                                }
                            }
                            val list = names.take(3)
                            when (list.size) {
                                0 -> null
                                1 -> list[0]
                                2 -> "${list[0]} & ${list[1]}"
                                else -> "${list[0]}, ${list[1]} & ${list[2]}"
                            }
                        }
                    }

                    val isSelectionMode = selectedMessageIds.isNotEmpty()
                    val allDaySelected = item.cloudMessageIds.isNotEmpty() &&
                        item.cloudMessageIds.all { it in selectedMessageIds }
                    Row(
                        modifier = Modifier
                            .animateItem()
                            .fillMaxWidth()
                            .padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!dayLocations.isNullOrBlank()) {
                                Text(
                                    text = dayLocations!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                                )
                            }
                        }
                        if (isSelectionMode && item.cloudMessageIds.isNotEmpty()) {
                            IconButton(
                                onClick = { onToggleDaySelection(item.cloudMessageIds) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = if (allDaySelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                    contentDescription = if (allDaySelected) "Deselect day" else "Select day",
                                    tint = if (allDaySelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
                is TimelineGridItem.MediaTile -> {
                    val isSelected = item.entry is GalleryEntry.Cloud &&
                        item.entry.item.messageId in selectedMessageIds
                    val uploadProgress = if (item.entry is GalleryEntry.Local) {
                        uploadProgressByName[item.entry.item.displayName.lowercase()]
                    } else null
                    val isQueued = item.entry is GalleryEntry.Local &&
                        uploadProgress == null &&
                        item.entry.item.displayName.lowercase() in queuedFileNames
                    Box(modifier = Modifier.animateItem()) {
                        MediaLargeTile(
                            entry = item.entry,
                            thumbnailCache = thumbnailCache,
                            isSelectionMode = selectedMessageIds.isNotEmpty(),
                            isSelected = isSelected,
                            uploadProgress = uploadProgress,
                            isQueued = isQueued,
                            onRequestThumbnail = onRequestThumbnail,
                            onClick = { onClick(item.entry) },
                            onLongClick = { onLongClick(item.entry) }
                        )
                    }
                }
            }
        }
        }

        if (timelineItems.size > 10) {
            val haptic = LocalHapticFeedback.current
            val density = LocalDensity.current
            val scrollbarScope = rememberCoroutineScope()
            var containerHeightPx by remember { mutableIntStateOf(1) }
            var isDraggingScrollbar by remember { mutableStateOf(false) }
            var dragFraction by remember { mutableFloatStateOf(0f) }
            var lastHapticMonth by remember { mutableStateOf<String?>(null) }

            val visibleFraction by remember(timelineItems.size) {
                derivedStateOf {
                    (gridState.firstVisibleItemIndex.toFloat() /
                        (timelineItems.size - 1).coerceAtLeast(1)).coerceIn(0f, 1f)
                }
            }
            val activeFraction = if (isDraggingScrollbar) dragFraction else visibleFraction
            val thumbHeightPx = with(density) { 48.dp.toPx() }
            val maxOffsetPx = (containerHeightPx - thumbHeightPx).coerceAtLeast(1f)
            val thumbOffsetY = (activeFraction * maxOffsetPx).toInt()

            val activeIndex = (activeFraction * (timelineItems.size - 1)).toInt()
                .coerceIn(0, timelineItems.lastIndex)
            val activeMonthLabel = remember(activeIndex, timelineItems) {
                var found: String? = null
                for (i in activeIndex downTo 0) {
                    val item = timelineItems[i]
                    if (item is TimelineGridItem.MonthHeader) {
                        found = item.title
                        break
                    }
                }
                found ?: ""
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { containerHeightPx = it.height.coerceAtLeast(1) }
            ) {
                if (isDraggingScrollbar && activeMonthLabel.isNotEmpty()) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(20.dp),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(end = 36.dp)
                            .offset {
                                IntOffset(0, thumbOffsetY)
                            }
                    ) {
                        Text(
                            text = activeMonthLabel,
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .width(28.dp)
                        .fillMaxSize()
                        .pointerInput(timelineItems.size, containerHeightPx) {
                            detectVerticalDragGestures(
                                onDragStart = { offset ->
                                    isDraggingScrollbar = true
                                    dragFraction = (offset.y / containerHeightPx.toFloat()).coerceIn(0f, 1f)
                                    val idx = (dragFraction * (timelineItems.size - 1)).toInt()
                                        .coerceIn(0, timelineItems.lastIndex)
                                    scrollbarScope.launch { gridState.scrollToItem(idx) }
                                },
                                onDragEnd = {
                                    isDraggingScrollbar = false
                                    lastHapticMonth = null
                                },
                                onDragCancel = {
                                    isDraggingScrollbar = false
                                    lastHapticMonth = null
                                },
                                onVerticalDrag = { change, _ ->
                                    change.consume()
                                    dragFraction = (change.position.y / containerHeightPx.toFloat()).coerceIn(0f, 1f)
                                    val idx = (dragFraction * (timelineItems.size - 1)).toInt()
                                        .coerceIn(0, timelineItems.lastIndex)
                                    var month: String? = null
                                    for (i in idx downTo 0) {
                                        val item = timelineItems[i]
                                        if (item is TimelineGridItem.MonthHeader) {
                                            month = item.title
                                            break
                                        }
                                    }
                                    if (month != null && month != lastHapticMonth) {
                                        lastHapticMonth = month
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    scrollbarScope.launch { gridState.scrollToItem(idx) }
                                }
                            )
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(end = 4.dp)
                            .offset {
                                IntOffset(0, thumbOffsetY)
                            }
                            .width(6.dp)
                            .height(48.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(
                                if (isDraggingScrollbar) Color.White else Color.White.copy(alpha = 0.45f)
                            )
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MediaLargeTile(
    entry: GalleryEntry,
    thumbnailCache: Map<Int, String>,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    uploadProgress: Float?,
    isQueued: Boolean,
    onRequestThumbnail: (Int) -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val isVideo = when (entry) {
        is GalleryEntry.Cloud -> entry.isVideo
        is GalleryEntry.Local -> entry.isVideo
    }
    val isBackedUp = when (entry) {
        is GalleryEntry.Cloud -> entry.isBackedUp
        is GalleryEntry.Local -> entry.isBackedUp
    }
    var durationMillis by remember(entry) {
        mutableLongStateOf(
            when (entry) {
                is GalleryEntry.Cloud -> entry.item.durationSeconds * 1000L
                is GalleryEntry.Local -> entry.item.durationMillis
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        when (entry) {
            is GalleryEntry.Cloud -> {
                val thumbId = entry.item.thumbnailFileId ?: entry.item.fileId
                val thumbPath = thumbnailCache[thumbId]
                LaunchedEffect(thumbId) {
                    if (thumbPath == null) {
                        onRequestThumbnail(thumbId)
                    }
                }
                if (thumbPath != null) {
                    if (entry.item.isVideo && entry.item.thumbnailFileId == null) {
                        val videoThumb by produceState<Bitmap?>(initialValue = null, thumbPath) {
                            value = withContext(Dispatchers.IO) {
                                val retriever = MediaMetadataRetriever()
                                try {
                                    retriever.setDataSource(thumbPath)
                                    val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                                        ?.toLongOrNull() ?: 0L
                                    if (dur > 0L) {
                                        durationMillis = dur
                                    }
                                    retriever.getFrameAtTime(0)
                                } catch (_: Exception) {
                                    null
                                } finally {
                                    try {
                                        retriever.release()
                                    } catch (_: Exception) {
                                    }
                                }
                            }
                        }
                        if (videoThumb != null) {
                            Image(
                                bitmap = videoThumb!!.asImageBitmap(),
                                contentDescription = entry.item.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    } else {
                        AsyncImage(
                            model = File(thumbPath),
                            contentDescription = entry.item.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    }
                }
            }
            is GalleryEntry.Local -> {
                if (entry.item.isVideo) {
                    val context = LocalContext.current
                    val videoThumb by produceState<Bitmap?>(initialValue = null, entry.item.uriString) {
                        value = withContext(Dispatchers.IO) {
                            try {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                    context.contentResolver.loadThumbnail(
                                        Uri.parse(entry.item.uriString),
                                        Size(400, 400),
                                        null
                                    )
                                } else {
                                    @Suppress("DEPRECATION")
                                    MediaStore.Video.Thumbnails.getThumbnail(
                                        context.contentResolver,
                                        entry.item.id,
                                        MediaStore.Video.Thumbnails.MINI_KIND,
                                        null
                                    )
                                }
                            } catch (_: Exception) {
                                val retriever = MediaMetadataRetriever()
                                try {
                                    retriever.setDataSource(context, Uri.parse(entry.item.uriString))
                                    retriever.getFrameAtTime(0)
                                } catch (_: Exception) {
                                    null
                                } finally {
                                    try {
                                        retriever.release()
                                    } catch (_: Exception) {
                                    }
                                }
                            }
                        }
                    }
                    if (videoThumb != null) {
                        Image(
                            bitmap = videoThumb!!.asImageBitmap(),
                            contentDescription = entry.item.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        }
                    }
                } else {
                    AsyncImage(
                        model = Uri.parse(entry.item.uriString),
                        contentDescription = entry.item.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        if (isVideo) {
            Icon(
                imageVector = Icons.Default.PlayCircleFilled,
                contentDescription = "Video",
                tint = Color.White.copy(alpha = 0.9f),
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(36.dp)
            )
        }

        if (isVideo && durationMillis > 0L && !(isSelectionMode && entry is GalleryEntry.Cloud)) {
            Surface(
                color = Color.Black.copy(alpha = 0.65f),
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
            ) {
                Text(
                    text = formatVideoDuration(durationMillis),
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }

        Surface(
            color = Color.Black.copy(alpha = 0.55f),
            shape = CircleShape,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(6.dp)
        ) {
            Icon(
                imageVector = if (isBackedUp) Icons.Default.CloudDone else Icons.Default.CloudOff,
                contentDescription = if (isBackedUp) "Backed up" else "Not backed up",
                tint = if (isBackedUp) Color(0xFF81C784) else Color.White.copy(alpha = 0.8f),
                modifier = Modifier
                    .padding(4.dp)
                    .size(16.dp)
            )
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
                    modifier = Modifier.size(36.dp),
                    strokeWidth = 3.dp,
                    color = Color.White
                )
            }
        } else if (isQueued) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Schedule,
                    contentDescription = "Queued for upload",
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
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
                    modifier = Modifier.size(36.dp),
                    strokeWidth = 3.dp,
                    color = Color.White
                )
            }
        } else if (isQueued) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Schedule,
                    contentDescription = "Queued for upload",
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        if (isSelectionMode && entry is GalleryEntry.Cloud) {
            Icon(
                imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                contentDescription = if (isSelected) "Selected" else "Not selected",
                tint = if (isSelected) MaterialTheme.colorScheme.primary else Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(22.dp)
            )
        }
    }
}

@Composable
private fun SettingsScreen(
    autoSyncEnabled: Boolean,
    onAutoSyncChanged: (Boolean) -> Unit,
    wifiOnlySync: Boolean,
    onWifiOnlySyncChanged: (Boolean) -> Unit,
    isDarkMode: Boolean,
    onDarkModeChanged: (Boolean) -> Unit,
    isSyncing: Boolean,
    syncStatusText: String?,
    onSyncNow: () -> Unit,
    userName: String,
    onLogout: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Backup & Sync",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-sync Media", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Automatically back up new photos and videos from DCIM/Camera",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(checked = autoSyncEnabled, onCheckedChange = onAutoSyncChanged)
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Wi-Fi Only Sync", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Only back up media when connected to Wi-Fi",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(checked = wifiOnlySync, onCheckedChange = onWifiOnlySyncChanged)
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )

                Button(
                    onClick = onSyncNow,
                    enabled = !isSyncing,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (isSyncing) "Syncing..." else "Sync Now")
                }
                if (!syncStatusText.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(syncStatusText, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        Text(
            text = "Display",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Dark Mode", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Use dark theme",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(checked = isDarkMode, onCheckedChange = onDarkModeChanged)
            }
        }

        Text(
            text = "Account",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                var showLogoutConfirm by remember { mutableStateOf(false) }
                Text("Signed in as $userName", style = MaterialTheme.typography.bodyMedium)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                OutlinedButton(
                    onClick = { showLogoutConfirm = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Log Out")
                }
                if (showLogoutConfirm) {
                    AlertDialog(
                        onDismissRequest = { showLogoutConfirm = false },
                        title = { Text("Log Out?") },
                        text = { Text("Are you sure you want to log out of your Telegram account?") },
                        confirmButton = {
                            TextButton(onClick = {
                                showLogoutConfirm = false
                                onLogout()
                            }) {
                                Text("Log Out")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showLogoutConfirm = false }) {
                                Text("Cancel")
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AboutScreen(
    isCheckingUpdate: Boolean,
    updateStatusMessage: String?,
    onCheckForUpdates: () -> Unit
) {
    val context = LocalContext.current
    val versionName = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0"
        } catch (_: Exception) {
            "1.0"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Memories",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Version $versionName",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "Developer: harbroi",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        HorizontalDivider()
        Text(
            text = "Automatically back up and sync photos from DCIM/Camera to Telegram using the Telegram API.",
            style = MaterialTheme.typography.bodyLarge
        )
        Text(
            text = "Storage: Unlimited (2 GB max per file)",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(
            onClick = onCheckForUpdates,
            enabled = !isCheckingUpdate,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (isCheckingUpdate) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Checking...")
            } else {
                Text("Check for Updates")
            }
        }
        if (!updateStatusMessage.isNullOrBlank()) {
            Text(
                text = updateStatusMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Image(
            painter = painterResource(id = R.drawable.login_banner),
            contentDescription = "Memories",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .clip(RoundedCornerShape(12.dp))
        )
    }
}

private fun buildTimelineItems(entries: List<GalleryEntry>): List<TimelineGridItem> {
    val monthFormat = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
    val dayFormat = SimpleDateFormat("EEE, MMM d", Locale.getDefault())

    val result = mutableListOf<TimelineGridItem>()
    var lastMonth: String? = null
    var lastDay: String? = null
    var currentDayHeaderIndex = -1
    val currentDayCloudIds = mutableListOf<Long>()
    val currentDayEntries = mutableListOf<GalleryEntry>()

    fun flushDayHeader() {
        if (currentDayHeaderIndex >= 0 && lastDay != null) {
            result[currentDayHeaderIndex] = TimelineGridItem.DayHeader(
                lastDay!!,
                currentDayCloudIds.toList(),
                currentDayEntries.toList()
            )
        }
    }

    for (entry in entries) {
        val millis = when (entry) {
            is GalleryEntry.Cloud -> entry.dateMillis
            is GalleryEntry.Local -> entry.dateMillis
        }
        val date = Date(millis)
        val monthStr = monthFormat.format(date)
        val dayStr = dayFormat.format(date)

        if (monthStr != lastMonth) {
            flushDayHeader()
            result.add(TimelineGridItem.MonthHeader(monthStr))
            lastMonth = monthStr
            lastDay = null
            currentDayHeaderIndex = -1
            currentDayCloudIds.clear()
            currentDayEntries.clear()
        }
        if (dayStr != lastDay) {
            flushDayHeader()
            lastDay = dayStr
            currentDayCloudIds.clear()
            currentDayEntries.clear()
            currentDayHeaderIndex = result.size
            result.add(TimelineGridItem.DayHeader(dayStr, emptyList(), emptyList()))
        }
        if (entry is GalleryEntry.Cloud) {
            currentDayCloudIds.add(entry.item.messageId)
        }
        currentDayEntries.add(entry)
        result.add(TimelineGridItem.MediaTile(entry))
    }
    flushDayHeader()
    return result
}

private fun formatVideoDuration(millis: Long): String {
    val totalSeconds = (millis / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.getDefault(), "%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
    }
}

private fun formatReleaseNotes(raw: String): androidx.compose.ui.text.AnnotatedString {
    val boldRegex = Regex("""\*\*(.+?)\*\*""")
    val lines = raw.lines()
    return androidx.compose.ui.text.buildAnnotatedString {
        lines.forEachIndexed { index, line ->
            val trimmed = line.trim()
            val isHeading = trimmed.startsWith("#")
            val formattedLine = when {
                isHeading -> trimmed.trimStart('#').trim()
                trimmed.startsWith("- ") -> "• ${trimmed.removePrefix("- ").trim()}"
                trimmed.startsWith("* ") -> "• ${trimmed.removePrefix("* ").trim()}"
                else -> trimmed
            }

            if (isHeading) {
                pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold))
                append(formattedLine.replace("**", ""))
                pop()
            } else {
                var lastIndex = 0
                for (match in boldRegex.findAll(formattedLine)) {
                    if (match.range.first > lastIndex) {
                        append(formattedLine.substring(lastIndex, match.range.first))
                    }
                    pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold))
                    append(match.groupValues[1])
                    pop()
                    lastIndex = match.range.last + 1
                }
                if (lastIndex < formattedLine.length) {
                    append(formattedLine.substring(lastIndex))
                }
            }

            if (index < lines.lastIndex) {
                append("\n")
            }
        }
    }
}

private fun matchesWildcard(text: String, query: String): Boolean {
    val q = query.trim()
    if (q.isEmpty()) return true
    if (!q.contains('*') && !q.contains('?')) {
        return text.contains(q, ignoreCase = true)
    }
    val regexPattern = buildString {
        append(".*")
        for (ch in q) {
            when (ch) {
                '*' -> append(".*")
                '?' -> append('.')
                else -> append(Regex.escape(ch.toString()))
            }
        }
        append(".*")
    }
    return Regex(regexPattern, RegexOption.IGNORE_CASE).matches(text)
}

@Composable
private fun FloatingBottomNavBar(
    selectedSection: SidebarSection,
    onSelectSection: (SidebarSection) -> Unit,
    modifier: Modifier = Modifier
) {
    var showMenu by remember { mutableStateOf(false) }
    val isMenuSection = selectedSection == SidebarSection.LOCKED ||
        selectedSection == SidebarSection.SETTINGS ||
        selectedSection == SidebarSection.ABOUT

    Surface(
        shape = RoundedCornerShape(32.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.95f),
        shadowElevation = 10.dp,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FloatingNavItem(
                label = "Photos",
                icon = Icons.Default.PhotoLibrary,
                selected = selectedSection == SidebarSection.PHOTOS,
                onClick = { onSelectSection(SidebarSection.PHOTOS) }
            )
            FloatingNavItem(
                label = "Memories",
                icon = Icons.Default.AutoAwesome,
                selected = selectedSection == SidebarSection.MEMORIES,
                onClick = { onSelectSection(SidebarSection.MEMORIES) }
            )
            FloatingNavItem(
                label = "Album",
                icon = Icons.Default.PhotoAlbum,
                selected = selectedSection == SidebarSection.ALBUM,
                onClick = { onSelectSection(SidebarSection.ALBUM) }
            )
            Box {
                FloatingNavItem(
                    label = "Menu",
                    icon = Icons.Default.Menu,
                    selected = isMenuSection,
                    onClick = { showMenu = true }
                )
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Locked") },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                        onClick = {
                            showMenu = false
                            onSelectSection(SidebarSection.LOCKED)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Settings") },
                        leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                        onClick = {
                            showMenu = false
                            onSelectSection(SidebarSection.SETTINGS)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("About") },
                        leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) },
                        onClick = {
                            showMenu = false
                            onSelectSection(SidebarSection.ABOUT)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingNavItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    val selectedContentColor = MaterialTheme.colorScheme.onSurface
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = if (selected) selectedContentColor.copy(alpha = 0.12f) else Color.Transparent,
        modifier = Modifier
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) selectedContentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) selectedContentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            )
        }
    }
}
