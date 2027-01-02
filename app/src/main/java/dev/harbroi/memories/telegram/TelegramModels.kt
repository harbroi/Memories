package dev.harbroi.memories.telegram

enum class AuthStep {
    Loading,
    Phone,
    Code,
    Password,
    Email,
    EmailCode,
    Ready
}

enum class SidebarSection(val label: String) {
    PHOTOS("Photos"),
    MEMORIES("Memories"),
    ALBUM("Album"),
    LOCKED("Locked"),
    SETTINGS("Settings"),
    ABOUT("About")
}

enum class UploadState {
    QUEUED,
    ACTIVE,
    DONE,
    FAILED,
    CANCELLED
}

data class TelegramFileItem(
    val messageId: Long,
    val name: String,
    val folderPath: String,
    val size: Long,
    val dateMillis: Long,
    val fileId: Int,
    val mimeType: String,
    val thumbnailFileId: Int? = null,
    val isPhoto: Boolean = false,
    val uploadedDateMillis: Long = dateMillis,
    val durationSeconds: Int = 0,
    val isFavorite: Boolean = false
) {
    val isImage: Boolean
        get() = isPhoto || mimeType.startsWith("image/", ignoreCase = true) ||
            name.lowercase().let {
                it.endsWith(".jpg") || it.endsWith(".jpeg") || it.endsWith(".png") ||
                    it.endsWith(".gif") || it.endsWith(".webp") || it.endsWith(".bmp") ||
                    it.endsWith(".heic") || it.endsWith(".heif")
            }

    val isVideo: Boolean
        get() = mimeType.startsWith("video/", ignoreCase = true) ||
            name.lowercase().let {
                it.endsWith(".mp4") || it.endsWith(".m4v") || it.endsWith(".mov") ||
                    it.endsWith(".mkv") || it.endsWith(".webm") || it.endsWith(".avi")
            }
}

data class TelegramSavedData(
    val folders: Set<String> = setOf("/"),
    val folderMarkerIds: Map<String, List<Long>> = emptyMap(),
    val files: List<TelegramFileItem> = emptyList()
)

data class UploadJob(
    val id: String,
    val fileName: String,
    val uriString: String,
    val folderPath: String,
    val progress: Float = 0f,
    val state: UploadState = UploadState.QUEUED,
    val error: String? = null
)

data class UserProfile(
    val id: Long = 0L,
    val displayName: String = "User",
    val initials: String = "?",
    val isPremium: Boolean = false,
    val avatarPath: String? = null
)

data class LocalMediaItem(
    val id: Long,
    val displayName: String,
    val uriString: String,
    val size: Long,
    val dateTakenMillis: Long,
    val mimeType: String,
    val isVideo: Boolean,
    val isUploaded: Boolean = false,
    val durationMillis: Long = 0L
)
