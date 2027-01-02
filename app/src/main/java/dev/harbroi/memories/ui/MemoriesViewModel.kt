package dev.harbroi.memories.ui

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.app.NotificationCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.core.content.FileProvider
import dev.harbroi.memories.R
import dev.harbroi.memories.sync.AutoSyncWorker
import dev.harbroi.memories.sync.UploadCancelBus
import dev.harbroi.memories.sync.UploadCancelReceiver
import dev.harbroi.memories.telegram.AuthStep
import dev.harbroi.memories.telegram.LocalMediaItem
import dev.harbroi.memories.telegram.SidebarSection
import dev.harbroi.memories.telegram.TelegramFileItem
import dev.harbroi.memories.telegram.TelegramService
import dev.harbroi.memories.telegram.UploadJob
import dev.harbroi.memories.telegram.UploadState
import dev.harbroi.memories.telegram.UserProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val versionName: String,
    val releaseNotes: String,
    val apkUrl: String,
    val apkName: String
)

data class TripHighlight(
    val title: String,
    val coverItem: TelegramFileItem,
    val items: List<TelegramFileItem>
)

class MemoriesViewModel(application: Application) : AndroidViewModel(application) {

    val service: TelegramService = TelegramService.getInstance(application)
    private val prefs = application.getSharedPreferences("memories_prefs", Context.MODE_PRIVATE)

    val authStep: StateFlow<AuthStep> = service.authStep
    val authError: StateFlow<String?> = service.authError
    val userProfile: StateFlow<UserProfile> = service.userProfile

    private val _selectedSection = MutableStateFlow(SidebarSection.PHOTOS)
    val selectedSection: StateFlow<SidebarSection> = _selectedSection.asStateFlow()

    private val _allCloudFiles = MutableStateFlow<List<TelegramFileItem>>(emptyList())
    val allCloudFiles: StateFlow<List<TelegramFileItem>> = _allCloudFiles.asStateFlow()

    private val _localCameraItems = MutableStateFlow<List<LocalMediaItem>>(emptyList())
    val localCameraItems: StateFlow<List<LocalMediaItem>> = _localCameraItems.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _syncStatusText = MutableStateFlow<String?>(null)
    val syncStatusText: StateFlow<String?> = _syncStatusText.asStateFlow()

    private val _autoSyncEnabled = MutableStateFlow(prefs.getBoolean("auto_sync_camera", false))
    val autoSyncEnabled: StateFlow<Boolean> = _autoSyncEnabled.asStateFlow()

    private val _wifiOnlySync = MutableStateFlow(prefs.getBoolean("wifi_only_sync", true))
    val wifiOnlySync: StateFlow<Boolean> = _wifiOnlySync.asStateFlow()

    private val _isDarkMode = MutableStateFlow(prefs.getBoolean("dark_mode", true))
    val isDarkMode: StateFlow<Boolean> = _isDarkMode.asStateFlow()

    private val _gridColumns = MutableStateFlow(prefs.getInt("grid_columns", 4).coerceIn(2, 4))
    val gridColumns: StateFlow<Int> = _gridColumns.asStateFlow()

    private val _isLockedFolderUnlocked = MutableStateFlow(false)
    val isLockedFolderUnlocked: StateFlow<Boolean> = _isLockedFolderUnlocked.asStateFlow()

    private val _moveProgressText = MutableStateFlow<String?>(null)
    val moveProgressText: StateFlow<String?> = _moveProgressText.asStateFlow()

    private val _uploadJobs = MutableStateFlow<List<UploadJob>>(emptyList())
    val uploadJobs: StateFlow<List<UploadJob>> = _uploadJobs.asStateFlow()

    private val _uploadProgressByName = MutableStateFlow<Map<String, Float>>(emptyMap())
    val uploadProgressByName: StateFlow<Map<String, Float>> = _uploadProgressByName.asStateFlow()

    private val _queuedFileNames = MutableStateFlow<Set<String>>(emptySet())
    val queuedFileNames: StateFlow<Set<String>> = _queuedFileNames.asStateFlow()

    private val _availableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    val availableUpdate: StateFlow<AppUpdateInfo?> = _availableUpdate.asStateFlow()

    private val _isCheckingUpdate = MutableStateFlow(false)
    val isCheckingUpdate: StateFlow<Boolean> = _isCheckingUpdate.asStateFlow()

    private val _updateDownloadProgress = MutableStateFlow<Float?>(null)
    val updateDownloadProgress: StateFlow<Float?> = _updateDownloadProgress.asStateFlow()

    private val _updateStatusMessage = MutableStateFlow<String?>(null)
    val updateStatusMessage: StateFlow<String?> = _updateStatusMessage.asStateFlow()

    private val _locationByName = MutableStateFlow<Map<String, String>>(emptyMap())
    val locationByName: StateFlow<Map<String, String>> = _locationByName.asStateFlow()

    private val _tripHighlights = MutableStateFlow<List<TripHighlight>>(emptyList())
    val tripHighlights: StateFlow<List<TripHighlight>> = _tripHighlights.asStateFlow()

    private val _thumbnailCache = MutableStateFlow<Map<Int, String>>(emptyMap())
    val thumbnailCache: StateFlow<Map<Int, String>> = _thumbnailCache.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val loadingThumbnails = mutableSetOf<Int>()
    private var syncJob: Job? = null
    private var manualUploadJob: Job? = null
    private var locationIndexJob: Job? = null
    @Volatile
    private var uploadsCancelled = false

    init {
        viewModelScope.launch {
            authStep.collect { step ->
                if (step == AuthStep.Ready) {
                    refreshAll()
                }
            }
        }
        if (_autoSyncEnabled.value) {
            scheduleBackgroundSync(true)
        }
        viewModelScope.launch {
            UploadCancelBus.events.collect {
                cancelUploads()
            }
        }
        checkForUpdates(manual = false)
    }

    fun selectSection(section: SidebarSection) {
        _selectedSection.value = section
    }

    fun setLockedFolderUnlocked(unlocked: Boolean) {
        _isLockedFolderUnlocked.value = unlocked
    }

    fun setAutoSyncEnabled(enabled: Boolean) {
        _autoSyncEnabled.value = enabled
        prefs.edit().putBoolean("auto_sync_camera", enabled).apply()
        scheduleBackgroundSync(enabled)
        if (enabled && authStep.value == AuthStep.Ready) {
            syncCameraFolder()
        }
    }

    fun setWifiOnlySync(enabled: Boolean) {
        _wifiOnlySync.value = enabled
        prefs.edit().putBoolean("wifi_only_sync", enabled).apply()
        if (_autoSyncEnabled.value) {
            scheduleBackgroundSync(true)
        }
    }

    fun setDarkMode(enabled: Boolean) {
        _isDarkMode.value = enabled
        prefs.edit().putBoolean("dark_mode", enabled).apply()
    }

    private fun isOnWifi(): Boolean {
        val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    private fun scheduleBackgroundSync(enabled: Boolean) {
        val workManager = WorkManager.getInstance(getApplication())
        if (enabled) {
            val networkType = if (_wifiOnlySync.value) NetworkType.UNMETERED else NetworkType.CONNECTED
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(networkType)
                .build()
            val request = PeriodicWorkRequestBuilder<AutoSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            workManager.enqueueUniquePeriodicWork(
                "memories_auto_sync",
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        } else {
            workManager.cancelUniqueWork("memories_auto_sync")
        }
    }

    fun setGridColumns(columns: Int) {
        val clamped = columns.coerceIn(2, 4)
        _gridColumns.value = clamped
        prefs.edit().putInt("grid_columns", clamped).apply()
    }

    fun cancelUploads() {
        uploadsCancelled = true
        syncJob?.cancel()
        syncJob = null
        manualUploadJob?.cancel()
        manualUploadJob = null
        _isSyncing.value = false
        _syncStatusText.value = "Backup cancelled"
        _uploadProgressByName.value = emptyMap()
        _queuedFileNames.value = emptySet()
        _uploadJobs.update { list ->
            list.map {
                if (it.state == UploadState.QUEUED || it.state == UploadState.ACTIVE) {
                    it.copy(state = UploadState.CANCELLED)
                } else it
            }
        }
        showUploadCompleteNotification(
            title = "Upload cancelled",
            text = "Backup was cancelled"
        )
    }

    fun refreshAll() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val data = service.loadSavedMessagesData()
                val deduped = data.files
                    .filter { it.isImage || it.isVideo }
                    .sortedByDescending { it.dateMillis }
                    .distinctBy { it.name.lowercase() }
                _allCloudFiles.value = deduped
                if (deduped.isNotEmpty()) {
                    val known = prefs.getStringSet("uploaded_media_names", emptySet()).orEmpty().toMutableSet()
                    deduped.forEach { known.add(it.name.lowercase()) }
                    prefs.edit().putStringSet("uploaded_media_names", known).apply()
                }
                scanLocalCameraMedia()
                computeTripHighlights()
                if (_autoSyncEnabled.value) {
                    syncCameraFolder()
                }
            } catch (e: Exception) {
                _errorMessage.value = e.message ?: "Failed to load media"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun scanLocalCameraMedia() {
        viewModelScope.launch {
            val items = queryDcimCameraMedia()
            val cloudFiles = _allCloudFiles.value
            val updated = items.map { local ->
                local.copy(isUploaded = isAlreadyUploaded(local, cloudFiles))
            }
            _localCameraItems.value = updated
        }
    }

    fun checkAndRefreshIfNewLocalMedia() {
        if (authStep.value != AuthStep.Ready) return
        viewModelScope.launch {
            val items = queryDcimCameraMedia()
            val currentIds = _localCameraItems.value.map { it.id }.toSet()
            val hasNew = items.any { it.id !in currentIds }
            if (hasNew) {
                val cloudFiles = _allCloudFiles.value
                _localCameraItems.value = items.map { local ->
                    local.copy(isUploaded = isAlreadyUploaded(local, cloudFiles))
                }
                if (_autoSyncEnabled.value) {
                    syncCameraFolder()
                }
            }
        }
    }

    private fun isAlreadyUploaded(
        local: LocalMediaItem,
        cloudFiles: List<TelegramFileItem>
    ): Boolean {
        val uploadedNames = prefs.getStringSet("uploaded_media_names", emptySet()).orEmpty()
        return local.displayName.lowercase() in uploadedNames ||
            cloudFiles.any { cloud ->
                cloud.name.equals(local.displayName, ignoreCase = true)
            }
    }

    private suspend fun queryDcimCameraMedia(): List<LocalMediaItem> = withContext(Dispatchers.IO) {
        val resolver = getApplication<Application>().contentResolver
        val result = mutableListOf<LocalMediaItem>()

        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Files.getContentUri("external")
        }

        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.Files.FileColumns.DATE_TAKEN,
            MediaStore.Files.FileColumns.DATE_ADDED,
            MediaStore.Files.FileColumns.MIME_TYPE,
            MediaStore.Files.FileColumns.MEDIA_TYPE,
            MediaStore.Video.VideoColumns.DURATION
        )

        val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "(${MediaStore.Files.FileColumns.MEDIA_TYPE} = ? OR ${MediaStore.Files.FileColumns.MEDIA_TYPE} = ?) AND ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
        } else {
            "(${MediaStore.Files.FileColumns.MEDIA_TYPE} = ? OR ${MediaStore.Files.FileColumns.MEDIA_TYPE} = ?) AND ${MediaStore.MediaColumns.DATA} LIKE ?"
        }

        val selectionArgs = arrayOf(
            MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE.toString(),
            MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString(),
            "%DCIM/Camera%"
        )

        val sortOrder = "${MediaStore.Files.FileColumns.DATE_TAKEN} DESC, ${MediaStore.Files.FileColumns.DATE_ADDED} DESC"

        try {
            resolver.query(collection, projection, selection, selectionArgs, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.SIZE)
                val dateTakenCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_TAKEN)
                val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_ADDED)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MIME_TYPE)
                val typeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MEDIA_TYPE)
                val durationCol = cursor.getColumnIndex(MediaStore.Video.VideoColumns.DURATION)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol) ?: continue
                    val size = cursor.getLong(sizeCol)
                    val dateTaken = cursor.getLong(dateTakenCol).let {
                        if (it > 0L) it else cursor.getLong(dateAddedCol) * 1000L
                    }
                    val mime = cursor.getString(mimeCol) ?: "image/jpeg"
                    val mediaType = cursor.getInt(typeCol)
                    val isVideo = mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
                    val durationMillis = if (isVideo && durationCol >= 0 && !cursor.isNull(durationCol)) {
                        cursor.getLong(durationCol)
                    } else 0L
                    val contentUri = if (isVideo) {
                        ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                    } else {
                        ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                    }
                    result.add(
                        LocalMediaItem(
                            id = id,
                            displayName = name,
                            uriString = contentUri.toString(),
                            size = size,
                            dateTakenMillis = dateTaken,
                            mimeType = mime,
                            isVideo = isVideo,
                            durationMillis = durationMillis
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
        } catch (_: Exception) {
        }
        result
    }

    fun syncCameraFolder(ignoreDeleted: Boolean = false) {
        if (syncJob?.isActive == true) return
        if (_wifiOnlySync.value && !isOnWifi()) {
            _syncStatusText.value = "Sync paused: Wi-Fi only is enabled"
            return
        }
        uploadsCancelled = false
        syncJob = viewModelScope.launch {
            _isSyncing.value = true
            try {
                val localItems = queryDcimCameraMedia()
                var cloudFiles = _allCloudFiles.value
                if (cloudFiles.isEmpty()) {
                    val data = service.loadSavedMessagesData()
                    cloudFiles = data.files
                        .filter { it.isImage || it.isVideo }
                        .sortedByDescending { it.dateMillis }
                        .distinctBy { it.name.lowercase() }
                    _allCloudFiles.value = cloudFiles
                    if (cloudFiles.isNotEmpty()) {
                        val known = prefs.getStringSet("uploaded_media_names", emptySet()).orEmpty().toMutableSet()
                        cloudFiles.forEach { known.add(it.name.lowercase()) }
                        prefs.edit().putStringSet("uploaded_media_names", known).apply()
                    }
                }
                val deletedNames = if (ignoreDeleted) {
                    emptySet()
                } else {
                    prefs.getStringSet("deleted_media_names", emptySet()).orEmpty()
                }
                val pending = localItems.filter {
                    !isAlreadyUploaded(it, cloudFiles) &&
                        it.size < TelegramService.MAX_FILE_SIZE_REGULAR &&
                        it.displayName.lowercase() !in deletedNames
                }
                if (pending.isEmpty()) {
                    _syncStatusText.value = "All backed up"
                    _localCameraItems.value = localItems.map {
                        it.copy(isUploaded = isAlreadyUploaded(it, cloudFiles))
                    }
                    return@launch
                }

                _queuedFileNames.value = pending.map { it.displayName.lowercase() }.toSet()

                pending.forEachIndexed { index, item ->
                    if (uploadsCancelled) return@launch
                    val status = "Backing up ${index + 1}/${pending.size}: ${item.displayName}"
                    _syncStatusText.value = status
                    showUploadProgressNotification(
                        title = "Backing up ${index + 1}/${pending.size}",
                        text = item.displayName,
                        progress = 0,
                        max = 100
                    )
                    _queuedFileNames.update { it - item.displayName.lowercase() }
                    _uploadProgressByName.update { it + (item.displayName.lowercase() to 0f) }
                    try {
                        service.uploadFile(
                            uri = Uri.parse(item.uriString),
                            fileName = item.displayName,
                            folderPath = "/",
                            createdAtMillis = item.dateTakenMillis,
                            onProgress = { p ->
                                _uploadProgressByName.update { it + (item.displayName.lowercase() to p) }
                                showUploadProgressNotification(
                                    title = "Backing up ${index + 1}/${pending.size}",
                                    text = item.displayName,
                                    progress = (p * 100).toInt().coerceIn(0, 100),
                                    max = 100
                                )
                            }
                        )
                        _localCameraItems.update { list ->
                            list.map { if (it.id == item.id) it.copy(isUploaded = true) else it }
                        }
                        val known = prefs.getStringSet("uploaded_media_names", emptySet()).orEmpty().toMutableSet()
                        known.add(item.displayName.lowercase())
                        prefs.edit().putStringSet("uploaded_media_names", known).apply()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                    } finally {
                        _uploadProgressByName.update { it - item.displayName.lowercase() }
                    }
                }

                val refreshed = service.loadSavedMessagesData()
                _allCloudFiles.value = refreshed.files
                    .filter { it.isImage || it.isVideo }
                    .sortedByDescending { it.dateMillis }
                    .distinctBy { it.name.lowercase() }
                _localCameraItems.value = localItems.map {
                    it.copy(isUploaded = isAlreadyUploaded(it, _allCloudFiles.value))
                }
                _syncStatusText.value = "Backup complete"
                showUploadCompleteNotification(
                    title = "Backup complete",
                    text = "Backed up ${pending.size} item(s) from DCIM/Camera"
                )
            } finally {
                _isSyncing.value = false
                _queuedFileNames.value = emptySet()
            }
        }
    }

    fun uploadUris(uris: List<Uri>, folderPath: String = "/") {
        if (uris.isEmpty()) return
        val newJobs = uris.map { uri ->
            val name = resolveFileName(uri)
            UploadJob(
                id = UUID.randomUUID().toString(),
                fileName = name,
                uriString = uri.toString(),
                folderPath = folderPath
            )
        }
        _uploadJobs.update { it + newJobs }

        uploadsCancelled = false
        manualUploadJob = viewModelScope.launch {
            var successCount = 0
            var skippedExistingCount = 0
            for ((index, job) in newJobs.withIndex()) {
                val fileSize = resolveFileSize(Uri.parse(job.uriString))
                if (fileSize >= TelegramService.MAX_FILE_SIZE_REGULAR) {
                    _uploadJobs.update { list ->
                        list.map {
                            if (it.id == job.id) {
                                it.copy(state = UploadState.FAILED, error = "Skipped: file is 2 GB or larger")
                            } else it
                        }
                    }
                    continue
                }
                val alreadyExists = _allCloudFiles.value.any { cloud ->
                    cloud.name.equals(job.fileName, ignoreCase = true)
                }
                if (alreadyExists) {
                    skippedExistingCount++
                    _uploadJobs.update { list ->
                        list.map {
                            if (it.id == job.id) {
                                it.copy(state = UploadState.DONE, progress = 1f)
                            } else it
                        }
                    }
                    continue
                }
                _uploadJobs.update { list ->
                    list.map { if (it.id == job.id) it.copy(state = UploadState.ACTIVE) else it }
                }
                showUploadProgressNotification(
                    title = "Uploading ${index + 1}/${newJobs.size}",
                    text = job.fileName,
                    progress = 0,
                    max = 100
                )
                _queuedFileNames.update { it - job.fileName.lowercase() }
                _uploadProgressByName.update { it + (job.fileName.lowercase() to 0f) }
                try {
                    val createdAt = resolveCreatedAtMillis(Uri.parse(job.uriString))
                        ?: _localCameraItems.value.find { it.uriString == job.uriString }?.dateTakenMillis
                    service.uploadFile(
                        uri = Uri.parse(job.uriString),
                        fileName = job.fileName,
                        folderPath = job.folderPath,
                        createdAtMillis = createdAt
                    ) { progress ->
                        _uploadProgressByName.update { it + (job.fileName.lowercase() to progress) }
                        _uploadJobs.update { list ->
                            list.map { if (it.id == job.id) it.copy(progress = progress) else it }
                        }
                        showUploadProgressNotification(
                            title = "Uploading ${index + 1}/${newJobs.size}",
                            text = job.fileName,
                            progress = (progress * 100).toInt().coerceIn(0, 100),
                            max = 100
                        )
                    }
                    successCount++
                    _uploadJobs.update { list ->
                        list.map { if (it.id == job.id) it.copy(state = UploadState.DONE, progress = 1f) else it }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _errorMessage.value = e.message ?: "Upload failed"
                    _uploadJobs.update { list ->
                        list.map {
                            if (it.id == job.id) {
                                it.copy(state = UploadState.FAILED, error = e.message ?: "Upload failed")
                            } else it
                        }
                    }
                } finally {
                    _uploadProgressByName.update { it - job.fileName.lowercase() }
                }
            }
            if (uploadsCancelled) return@launch
            if (successCount == 0 && skippedExistingCount > 0) {
                showUploadCompleteNotification(
                    title = "Already backed up",
                    text = "$skippedExistingCount item(s) already in Telegram"
                )
            } else {
                showUploadCompleteNotification(
                    title = "Upload complete",
                    text = "Uploaded $successCount of ${newJobs.size} item(s)"
                )
            }
            refreshAll()
        }
    }

    fun moveToLocked(items: List<TelegramFileItem>) {
        moveItemsToFolder(items, TelegramService.LOCKED_FOLDER_PATH, "Moving to Locked")
    }

    fun removeFromLocked(items: List<TelegramFileItem>) {
        moveItemsToFolder(items, "/", "Unlocking")
    }

    fun createAlbum(albumName: String, items: List<TelegramFileItem>) {
        val cleanName = albumName.trim().trim('/')
        if (cleanName.isBlank() || items.size < 2) return
        moveItemsToFolder(items, "/$cleanName", "Creating album")
    }

    fun deleteAlbum(items: List<TelegramFileItem>) {
        if (items.isEmpty()) return
        moveItemsToFolder(items, "/", "Deleting album")
    }

    private fun moveItemsToFolder(
        items: List<TelegramFileItem>,
        targetFolder: String,
        label: String
    ) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            var failedCount = 0
            var lastError: String? = null
            try {
                items.forEachIndexed { index, item ->
                    _moveProgressText.value = "$label: ${index + 1}/${items.size}"
                    try {
                        service.moveFileToFolder(item.messageId, targetFolder, item.dateMillis, item.isFavorite)
                        _allCloudFiles.update { list ->
                            list.map {
                                if (it.messageId == item.messageId) it.copy(folderPath = targetFolder) else it
                            }
                        }
                    } catch (e: Exception) {
                        failedCount++
                        lastError = e.message
                    }
                    if (index < items.lastIndex) {
                        kotlinx.coroutines.delay(150)
                    }
                }
                if (failedCount > 0) {
                    _errorMessage.value = "$failedCount item(s) failed: ${lastError ?: "Unknown error"}"
                }
                refreshAll()
            } finally {
                _moveProgressText.value = null
            }
        }
    }

    fun toggleFavorite(item: TelegramFileItem) {
        val newFav = !item.isFavorite
        _allCloudFiles.update { list ->
            list.map { if (it.messageId == item.messageId) it.copy(isFavorite = newFav) else it }
        }
        android.widget.Toast.makeText(
            getApplication(),
            if (newFav) "Added to Favorites" else "Removed from Favorites",
            android.widget.Toast.LENGTH_SHORT
        ).show()
        viewModelScope.launch {
            try {
                service.setFavorite(
                    messageId = item.messageId,
                    folderPath = item.folderPath,
                    createdAtMillis = item.dateMillis,
                    isFavorite = newFav
                )
                refreshAll()
            } catch (e: Exception) {
                _errorMessage.value = e.message ?: "Failed to update favorite"
            }
        }
    }

    fun deleteFiles(items: List<TelegramFileItem>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            try {
                val existingDeleted = prefs.getStringSet("deleted_media_names", emptySet()).orEmpty().toMutableSet()
                items.forEach { existingDeleted.add(it.name.lowercase()) }
                prefs.edit().putStringSet("deleted_media_names", existingDeleted).apply()
                service.deleteMessages(items.map { it.messageId })
                refreshAll()
            } catch (e: Exception) {
                _errorMessage.value = e.message ?: "Failed to delete"
            }
        }
    }

    fun downloadFiles(items: List<TelegramFileItem>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            var savedCount = 0
            withContext(Dispatchers.IO) {
                val resolver = getApplication<Application>().contentResolver
                for ((index, item) in items.withIndex()) {
                    try {
                        showDownloadProgressNotification(
                            title = "Downloading ${index + 1}/${items.size}",
                            text = item.name,
                            progress = 0
                        )
                        val localPath = service.downloadFileSync(
                            fileId = item.fileId,
                            priority = 32,
                            onProgress = { downloaded, total ->
                                val pct = ((downloaded.toFloat() / total.coerceAtLeast(1L).toFloat()) * 100f)
                                    .toInt()
                                    .coerceIn(0, 100)
                                showDownloadProgressNotification(
                                    title = "Downloading ${index + 1}/${items.size}",
                                    text = item.name,
                                    progress = pct
                                )
                            }
                        ) ?: continue
                        val sourceFile = File(localPath)
                        if (!sourceFile.exists()) continue

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            val collection = if (item.isVideo) {
                                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                            } else {
                                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                            }
                            val values = ContentValues().apply {
                                put(MediaStore.MediaColumns.DISPLAY_NAME, item.name)
                                put(MediaStore.MediaColumns.MIME_TYPE, item.mimeType)
                                if (item.dateMillis > 0L) {
                                    put(MediaStore.MediaColumns.DATE_TAKEN, item.dateMillis)
                                }
                                put(
                                    MediaStore.MediaColumns.RELATIVE_PATH,
                                    "${Environment.DIRECTORY_PICTURES}/Memories"
                                )
                                put(MediaStore.MediaColumns.IS_PENDING, 1)
                            }
                            val destUri = resolver.insert(collection, values) ?: continue
                            resolver.openOutputStream(destUri)?.use { out ->
                                sourceFile.inputStream().use { input ->
                                    input.copyTo(out)
                                }
                            }
                            values.clear()
                            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                            resolver.update(destUri, values, null, null)
                            savedCount++
                        } else {
                            @Suppress("DEPRECATION")
                            val picturesDir = Environment.getExternalStoragePublicDirectory(
                                Environment.DIRECTORY_PICTURES
                            )
                            val memoriesDir = File(picturesDir, "Memories").apply { mkdirs() }
                            val destFile = File(memoriesDir, item.name)
                            sourceFile.copyTo(destFile, overwrite = true)
                            savedCount++
                        }
                    } catch (_: Exception) {
                    }
                }
            }
            showDownloadCompleteNotification(
                "Saved $savedCount of ${items.size} item(s) to Pictures/Memories"
            )
        }
    }

    fun loadThumbnail(fileId: Int) {
        if (_thumbnailCache.value.containsKey(fileId) || !loadingThumbnails.add(fileId)) return
        viewModelScope.launch {
            try {
                val path = service.downloadFileSync(fileId, priority = 16)
                if (path != null && File(path).exists()) {
                    _thumbnailCache.update { it + (fileId to path) }
                }
            } finally {
                loadingThumbnails.remove(fileId)
            }
        }
    }

    private fun resolveFileName(uri: Uri): String {
        val resolver = getApplication<Application>().contentResolver
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val name = cursor.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "media_${System.currentTimeMillis()}"
    }

    private fun resolveFileSize(uri: Uri): Long {
        val resolver = getApplication<Application>().contentResolver
        resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0 && !cursor.isNull(idx)) {
                    return cursor.getLong(idx)
                }
            }
        }
        return try {
            resolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L
        } catch (_: Exception) {
            0L
        }
    }

    private fun resolveCreatedAtMillis(uri: Uri): Long? {
        val resolver = getApplication<Application>().contentResolver
        val exifUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                MediaStore.setRequireOriginal(uri)
            } catch (_: Exception) {
                uri
            }
        } else uri
        try {
            resolver.openInputStream(exifUri)?.use { input ->
                val exif = ExifInterface(input)
                val raw = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                    ?: exif.getAttribute(ExifInterface.TAG_DATETIME_DIGITIZED)
                    ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
                if (!raw.isNullOrBlank()) {
                    val fmt = java.text.SimpleDateFormat("yyyy:MM:dd HH:mm:ss", java.util.Locale.US)
                    fmt.parse(raw)?.time?.let { if (it > 0L) return it }
                }
            }
        } catch (_: Exception) {
        }

        val cols = arrayOf(
            MediaStore.MediaColumns.DATE_TAKEN,
            MediaStore.MediaColumns.DATE_ADDED,
            android.provider.DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        try {
            resolver.query(uri, cols, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val takenIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_TAKEN)
                    if (takenIdx >= 0 && !cursor.isNull(takenIdx)) {
                        val taken = cursor.getLong(takenIdx)
                        if (taken > 0L) return taken
                    }
                    val addedIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
                    if (addedIdx >= 0 && !cursor.isNull(addedIdx)) {
                        val added = cursor.getLong(addedIdx) * 1000L
                        if (added > 0L) return added
                    }
                    val modIdx = cursor.getColumnIndex(android.provider.DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                    if (modIdx >= 0 && !cursor.isNull(modIdx)) {
                        val mod = cursor.getLong(modIdx)
                        if (mod > 0L) return mod
                    }
                }
            }
        } catch (_: Exception) {
        }
        return null
    }

    private fun ensureNotificationChannel(): NotificationManager {
        val manager = getApplication<Application>().getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            "memories_uploads",
            "Media Uploads",
            NotificationManager.IMPORTANCE_LOW
        )
        manager.createNotificationChannel(channel)
        return manager
    }

    private fun showUploadProgressNotification(title: String, text: String, progress: Int, max: Int = 100) {
        if (uploadsCancelled) return
        val manager = ensureNotificationChannel()
        val cancelIntent = Intent(getApplication(), UploadCancelReceiver::class.java)
        val cancelPendingIntent = PendingIntent.getBroadcast(
            getApplication(),
            1001,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(getApplication(), "memories_uploads")
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(max, progress, false)
            .addAction(
                NotificationCompat.Action.Builder(
                    R.drawable.ic_notification,
                    "Cancel",
                    cancelPendingIntent
                ).build()
            )
            .build()
        manager.notify(1001, notification)
    }

    private fun showUploadCompleteNotification(title: String, text: String) {
        val manager = ensureNotificationChannel()
        val notification = NotificationCompat.Builder(getApplication(), "memories_uploads")
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(false)
            .setAutoCancel(true)
            .setProgress(0, 0, false)
            .build()
        manager.notify(1001, notification)
    }

    private fun showDownloadProgressNotification(title: String, text: String, progress: Int) {
        val manager = ensureNotificationChannel()
        val notification = NotificationCompat.Builder(getApplication(), "memories_uploads")
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progress, false)
            .build()
        manager.notify(1002, notification)
    }

    private fun showDownloadCompleteNotification(text: String) {
        val manager = ensureNotificationChannel()
        val folderUri = Uri.parse("content://com.android.externalstorage.documents/document/primary%3APictures%2FMemories")
        val openIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(folderUri, "vnd.android.document/directory")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val openPendingIntent = PendingIntent.getActivity(
            getApplication(),
            1002,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(getApplication(), "memories_uploads")
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Download complete")
            .setContentText(text)
            .setOngoing(false)
            .setAutoCancel(true)
            .setProgress(0, 0, false)
            .setContentIntent(openPendingIntent)
            .addAction(
                NotificationCompat.Action.Builder(
                    R.drawable.ic_notification,
                    "Open Folder",
                    openPendingIntent
                ).build()
            )
            .build()
        manager.notify(1002, notification)
    }

    fun dismissUpdateDialog() {
        _availableUpdate.value = null
    }

    fun checkForUpdates(manual: Boolean = false) {
        if (_isCheckingUpdate.value) return
        viewModelScope.launch {
            _isCheckingUpdate.value = true
            if (manual) {
                _updateStatusMessage.value = null
            }
            try {
                val update = withContext(Dispatchers.IO) { fetchLatestReleaseUpdate() }
                if (update != null) {
                    _availableUpdate.value = update
                } else if (manual) {
                    _updateStatusMessage.value = "You are on the latest version"
                }
            } catch (_: Exception) {
                if (manual) {
                    _updateStatusMessage.value = "Unable to check for updates"
                }
            } finally {
                _isCheckingUpdate.value = false
            }
        }
    }

    fun downloadAndInstallUpdate(update: AppUpdateInfo) {
        if (_updateDownloadProgress.value != null) return
        viewModelScope.launch {
            _updateDownloadProgress.value = 0f
            try {
                val apkFile = withContext(Dispatchers.IO) {
                    val dest = File(getApplication<Application>().cacheDir, update.apkName)
                    val conn = (URL(update.apkUrl).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 15000
                        readTimeout = 15000
                        instanceFollowRedirects = true
                    }
                    try {
                        val total = conn.contentLengthLong.coerceAtLeast(1L)
                        conn.inputStream.use { input ->
                            FileOutputStream(dest).use { output ->
                                val buf = ByteArray(8192)
                                var downloaded = 0L
                                while (true) {
                                    val read = input.read(buf)
                                    if (read <= 0) break
                                    output.write(buf, 0, read)
                                    downloaded += read
                                    _updateDownloadProgress.value = (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                }
                            }
                        }
                    } finally {
                        conn.disconnect()
                    }
                    dest
                }
                _availableUpdate.value = null
                val app = getApplication<Application>()
                val apkUri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", apkFile)
                val installIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(apkUri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                app.startActivity(installIntent)
            } catch (_: Exception) {
                _updateStatusMessage.value = "Failed to download update"
            } finally {
                _updateDownloadProgress.value = null
            }
        }
    }

    private fun fetchLatestReleaseUpdate(): AppUpdateInfo? {
        val conn = (URL("https://api.github.com/repos/harbroi/Memories/releases/latest").openConnection() as HttpURLConnection).apply {
            connectTimeout = 10000
            readTimeout = 10000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "MemoriesAndroid/1.0")
        }
        return try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val tagName = json.optString("tag_name").removePrefix("v").trim()
            if (tagName.isEmpty()) return null

            val app = getApplication<Application>()
            val currentVersion = try {
                app.packageManager.getPackageInfo(app.packageName, 0).versionName ?: "1.0"
            } catch (_: Exception) {
                "1.0"
            }
            if (!isNewerVersion(tagName, currentVersion)) return null

            val assets = json.optJSONArray("assets") ?: return null
            var apkUrl: String? = null
            var apkName = "Memories_v$tagName.apk"
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                val name = asset.optString("name")
                if (name.endsWith(".apk", ignoreCase = true)) {
                    apkUrl = asset.optString("browser_download_url")
                    apkName = name
                    break
                }
            }
            if (apkUrl.isNullOrBlank()) return null

            AppUpdateInfo(
                versionName = tagName,
                releaseNotes = json.optString("body"),
                apkUrl = apkUrl,
                apkName = apkName
            )
        } finally {
            conn.disconnect()
        }
    }

    private fun isNewerVersion(remote: String, current: String): Boolean {
        val rParts = remote.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val cParts = current.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(rParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }

    fun indexLocationsForSearch() {
        if (locationIndexJob?.isActive == true) return
        locationIndexJob = viewModelScope.launch(Dispatchers.IO) {
            val app = getApplication<Application>()
            val geocoder = android.location.Geocoder(app, java.util.Locale.getDefault())
            val items = _localCameraItems.value
            for (item in items) {
                val key = item.displayName.lowercase()
                if (_locationByName.value.containsKey(key)) continue
                try {
                    val rawUri = Uri.parse(item.uriString)
                    val targetUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        try {
                            MediaStore.setRequireOriginal(rawUri)
                        } catch (_: Exception) {
                            rawUri
                        }
                    } else rawUri
                    val latLng: Pair<Double, Double>? = if (item.isVideo) {
                        val retriever = android.media.MediaMetadataRetriever()
                        try {
                            retriever.setDataSource(app, targetUri)
                            val loc = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_LOCATION)
                            val m = loc?.let { Regex("""([+-]\d+(?:\.\d+)?)([+-]\d+(?:\.\d+)?)""").find(it) }
                            if (m != null) {
                                val lat = m.groupValues[1].toDoubleOrNull()
                                val lng = m.groupValues[2].toDoubleOrNull()
                                if (lat != null && lng != null && (lat != 0.0 || lng != 0.0)) lat to lng else null
                            } else null
                        } finally {
                            try {
                                retriever.release()
                            } catch (_: Exception) {
                            }
                        }
                    } else {
                        app.contentResolver.openInputStream(targetUri)?.use { input ->
                            val exif = ExifInterface(input)
                            val arr = FloatArray(2)
                            @Suppress("DEPRECATION")
                            if (exif.getLatLong(arr) && (arr[0] != 0f || arr[1] != 0f)) {
                                arr[0].toDouble() to arr[1].toDouble()
                            } else null
                        }
                    }
                    if (latLng != null) {
                        @Suppress("DEPRECATION")
                        val addr = geocoder.getFromLocation(latLng.first, latLng.second, 1)?.firstOrNull()
                        if (addr != null) {
                            val label = listOfNotNull(
                                addr.locality,
                                addr.subAdminArea,
                                addr.adminArea,
                                addr.countryName
                            ).distinct().joinToString(", ")
                            if (label.isNotBlank()) {
                                _locationByName.update { it + (key to label) }
                            }
                        }
                    }
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun computeTripHighlights() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val app = getApplication<Application>()
                val geocoder = android.location.Geocoder(app, java.util.Locale.getDefault())
                val localByName = _localCameraItems.value.associateBy { it.displayName.lowercase() }
                val cloudImages = _allCloudFiles.value.filter {
                    it.folderPath != TelegramService.LOCKED_FOLDER_PATH && it.isImage
                }
                if (cloudImages.isEmpty()) return@launch

                data class GeoItem(val item: TelegramFileItem, val lat: Double, val lng: Double)
                val geoItems = mutableListOf<GeoItem>()
                for (item in cloudImages) {
                    val local = localByName[item.name.lowercase()] ?: continue
                    try {
                        val rawUri = Uri.parse(local.uriString)
                        val exifUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            try {
                                MediaStore.setRequireOriginal(rawUri)
                            } catch (_: Exception) {
                                rawUri
                            }
                        } else rawUri
                        app.contentResolver.openInputStream(exifUri)?.use { input ->
                            val exif = ExifInterface(input)
                            val arr = FloatArray(2)
                            @Suppress("DEPRECATION")
                            if (exif.getLatLong(arr) && (arr[0] != 0f || arr[1] != 0f)) {
                                geoItems.add(GeoItem(item, arr[0].toDouble(), arr[1].toDouble()))
                            }
                        }
                    } catch (_: Exception) {
                    }
                }
                if (geoItems.size < 3) return@launch

                val homeBucket = geoItems
                    .groupBy { "${(it.lat * 10).toInt()},${(it.lng * 10).toInt()}" }
                    .maxByOrNull { it.value.size }
                    ?.value ?: return@launch
                val homeLat = homeBucket.map { it.lat }.average()
                val homeLng = homeBucket.map { it.lng }.average()

                val awayItems = geoItems.filter { g ->
                    val res = FloatArray(1)
                    android.location.Location.distanceBetween(homeLat, homeLng, g.lat, g.lng, res)
                    res[0] > 25_000f
                }.sortedBy { it.item.dateMillis }

                if (awayItems.isEmpty()) {
                    _tripHighlights.value = emptyList()
                    return@launch
                }

                val clusters = mutableListOf<MutableList<GeoItem>>()
                for (g in awayItems) {
                    val last = clusters.lastOrNull()
                    if (last == null || g.item.dateMillis - last.last().item.dateMillis > 2L * 86_400_000L) {
                        clusters.add(mutableListOf(g))
                    } else {
                        last.add(g)
                    }
                }

                val monthFmt = java.text.SimpleDateFormat("MMM yyyy", java.util.Locale.getDefault())
                val highlights = clusters.filter { it.size >= 2 }.map { cluster ->
                    val rep = cluster[cluster.size / 2]
                    val city = try {
                        @Suppress("DEPRECATION")
                        val addr = geocoder.getFromLocation(rep.lat, rep.lng, 1)?.firstOrNull()
                        addr?.locality ?: addr?.subAdminArea ?: addr?.adminArea ?: "Trip"
                    } catch (_: Exception) {
                        "Trip"
                    }
                    val dateStr = monthFmt.format(java.util.Date(cluster.first().item.dateMillis))
                    val title = if (city == "Trip") "Trip — $dateStr" else "Trip to $city — $dateStr"
                    TripHighlight(
                        title = title,
                        coverItem = cluster.first().item,
                        items = cluster.map { it.item }
                    )
                }.reversed()

                _tripHighlights.value = highlights
            } catch (_: Exception) {
            }
        }
    }

    fun sendPhoneNumber(phone: String) = viewModelScope.launch { service.sendPhoneNumber(phone) }
    fun sendCode(code: String) = viewModelScope.launch { service.sendCode(code) }
    fun sendPassword(password: String) = viewModelScope.launch { service.sendPassword(password) }
    fun sendEmail(email: String) = viewModelScope.launch { service.sendEmail(email) }
    fun sendEmailCode(code: String) = viewModelScope.launch { service.sendEmailCode(code) }
    fun logout() = viewModelScope.launch {
        prefs.edit()
            .remove("uploaded_media_names")
            .remove("deleted_media_names")
            .apply()
        _allCloudFiles.value = emptyList()
        _tripHighlights.value = emptyList()
        service.logout()
    }
}
