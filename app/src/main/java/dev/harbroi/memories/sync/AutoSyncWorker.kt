package dev.harbroi.memories.sync

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dev.harbroi.memories.telegram.AuthStep
import dev.harbroi.memories.telegram.TelegramService
import kotlinx.coroutines.delay

class AutoSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences("memories_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("auto_sync_camera", false)) {
            return Result.success()
        }
        if (prefs.getBoolean("wifi_only_sync", true)) {
            val cm = applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
            val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
            val onWifi = caps != null && (
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET)
                )
            if (!onWifi) {
                return Result.retry()
            }
        }

        val service = TelegramService.getInstance(applicationContext)
        service.onAppResumed()
        var attempts = 0
        while (service.authStep.value != AuthStep.Ready && attempts < 10) {
            delay(500)
            attempts++
        }
        if (service.authStep.value != AuthStep.Ready) {
            return Result.retry()
        }

        return try {
            val cloudData = service.loadSavedMessagesData()
            val cloudNames = cloudData.files.map { it.name.lowercase() }.toSet()
            val deletedNames = prefs.getStringSet("deleted_media_names", emptySet()).orEmpty()

            val resolver = applicationContext.contentResolver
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
                MediaStore.Files.FileColumns.MEDIA_TYPE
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

            resolver.query(collection, projection, selection, selectionArgs, null)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.SIZE)
                val dateTakenCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_TAKEN)
                val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_ADDED)
                val typeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MEDIA_TYPE)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol) ?: continue
                    val size = cursor.getLong(sizeCol)
                    val lower = name.lowercase()
                    if (lower in cloudNames || lower in deletedNames || size >= TelegramService.MAX_FILE_SIZE_REGULAR) {
                        continue
                    }
                    val dateTaken = cursor.getLong(dateTakenCol).let {
                        if (it > 0L) it else cursor.getLong(dateAddedCol) * 1000L
                    }
                    val isVideo = cursor.getInt(typeCol) == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
                    val uri: Uri = if (isVideo) {
                        ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                    } else {
                        ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                    }
                    try {
                        service.uploadFile(
                            uri = uri,
                            fileName = name,
                            folderPath = "/",
                            createdAtMillis = dateTaken,
                            onProgress = {}
                        )
                    } catch (_: Exception) {
                    }
                }
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
