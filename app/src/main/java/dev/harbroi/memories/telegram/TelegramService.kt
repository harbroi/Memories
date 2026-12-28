package dev.harbroi.memories.telegram

import android.content.Context
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class TelegramService private constructor(private val context: Context) {

    companion object {
        @Volatile
        private var instance: TelegramService? = null

        fun getInstance(context: Context): TelegramService {
            return instance ?: synchronized(this) {
                instance ?: TelegramService(context.applicationContext).also { instance = it }
            }
        }

        const val API_ID = 32899916
        const val API_HASH = "b124bf648bd0e0914aa261c00c296a1e"

        const val LOCKED_FOLDER_PATH = "/Locked"
        private const val FOLDER_PREFIX = "\uD83D\uDCC1 "
        private const val CREATED_AT_PREFIX = "\uD83D\uDCC5 "
        private const val FOLDER_MARKER_TAG = "#HBackupFolder"
        private const val HBACKUP_TAG = "#HBackup"
        private const val FAVORITE_TAG = "#Favorite"

        const val MAX_FILE_SIZE_REGULAR = 2000L * 1024 * 1024

        fun normalizeFolderPath(path: String?): String {
            if (path.isNullOrBlank()) return "/"
            val parts = path.replace('\\', '/')
                .split('/')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            return "/" + parts.joinToString("/")
        }

        fun parseFolderPath(text: String?): String {
            if (text.isNullOrBlank()) return "/"
            for (rawLine in text.split('\r', '\n')) {
                val line = rawLine.trim()
                if (line.startsWith(FOLDER_PREFIX)) {
                    return normalizeFolderPath(line.substring(FOLDER_PREFIX.length))
                }
            }
            return "/"
        }

        fun parseCreatedAtMillis(text: String?): Long? {
            if (text.isNullOrBlank()) return null
            for (rawLine in text.split('\r', '\n')) {
                val line = rawLine.trim()
                if (line.startsWith(CREATED_AT_PREFIX)) {
                    return line.substring(CREATED_AT_PREFIX.length).trim().toLongOrNull()
                }
            }
            return null
        }

        private fun addFolderAndParents(folders: MutableSet<String>, folderPath: String) {
            val norm = normalizeFolderPath(folderPath)
            folders.add("/")
            if (norm == "/") return
            var acc = ""
            for (part in norm.trim('/').split('/')) {
                acc += "/$part"
                folders.add(acc)
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val tdLibDir = File(context.filesDir, "tdlib").apply { mkdirs() }

    private val _authStep = MutableStateFlow(AuthStep.Loading)
    val authStep: StateFlow<AuthStep> = _authStep.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _userProfile = MutableStateFlow(UserProfile())
    val userProfile: StateFlow<UserProfile> = _userProfile.asStateFlow()

    private val fileProgressListeners = ConcurrentHashMap<Int, CopyOnWriteArrayList<(TdApi.File) -> Unit>>()
    private var savedMessagesChatId: Long = 0L
    private val tdlibParamsSent = AtomicBoolean(false)

    @Volatile
    private var client: Client = createTdClient()

    private fun createTdClient(): Client {
        return Client.create(
            { obj ->
                when (obj) {
                    is TdApi.UpdateAuthorizationState -> {
                        scope.launch { handleAuthState(obj.authorizationState) }
                    }
                    is TdApi.UpdateFile -> {
                        fileProgressListeners[obj.file.id]?.forEach { listener ->
                            listener(obj.file)
                        }
                    }
                }
            },
            null,
            null
        )
    }

    fun observeFile(fileId: Int, listener: (TdApi.File) -> Unit): () -> Unit {
        val list = fileProgressListeners.computeIfAbsent(fileId) { CopyOnWriteArrayList() }
        list.add(listener)
        return {
            list.remove(listener)
            if (list.isEmpty()) {
                fileProgressListeners.remove(fileId, list)
            }
        }
    }

    fun getFileBlocking(fileId: Int): TdApi.File? {
        val latch = CountDownLatch(1)
        val resultRef = AtomicReference<TdApi.File?>(null)
        client.send(TdApi.GetFile(fileId)) { obj ->
            if (obj is TdApi.File) {
                resultRef.set(obj)
            }
            latch.countDown()
        }
        latch.await(10, TimeUnit.SECONDS)
        return resultRef.get()
    }

    fun requestFileRange(fileId: Int, offset: Long, limit: Long = 0L, priority: Int = 32) {
        client.send(TdApi.DownloadFile(fileId, priority, offset, limit, false)) {}
    }

    fun cancelDownload(fileId: Int) {
        client.send(TdApi.CancelDownloadFile(fileId, false)) {}
    }

    fun deleteLocalFileBlocking(fileId: Int) {
        val latch = CountDownLatch(1)
        client.send(TdApi.DeleteFile(fileId)) {
            latch.countDown()
        }
        latch.await(5, TimeUnit.SECONDS)
    }

    init {
        scope.launch {
            try {
                send(TdApi.SetLogVerbosityLevel(1))
            } catch (_: Exception) {
            }
            ensureConnected()
        }
    }

    fun onAppResumed() {
        scope.launch {
            ensureConnected()
        }
    }

    private suspend fun ensureConnected() {
        try {
            val state = send(TdApi.GetAuthorizationState())
            handleAuthState(state)
            if (state is TdApi.AuthorizationStateReady) {
                send(TdApi.SetOption("online", TdApi.OptionValueBoolean(true)))
            }
        } catch (_: Exception) {
        }
    }

    private suspend fun <T : TdApi.Object> send(function: TdApi.Function<T>): T =
        suspendCancellableCoroutine { cont ->
            client.send(function) { result ->
                if (result is TdApi.Error) {
                    cont.resumeWithException(RuntimeException(result.message ?: "TDLib error ${result.code}"))
                } else {
                    @Suppress("UNCHECKED_CAST")
                    cont.resume(result as T)
                }
            }
        }

    private suspend fun handleAuthState(state: TdApi.AuthorizationState) {
        when (state) {
            is TdApi.AuthorizationStateWaitTdlibParameters -> {
                if (!tdlibParamsSent.compareAndSet(false, true)) return
                try {
                    send(
                        TdApi.SetTdlibParameters(
                            false,
                            File(tdLibDir, "db").absolutePath,
                            File(tdLibDir, "files").absolutePath,
                            ByteArray(0),
                            true,
                            true,
                            true,
                            false,
                            API_ID,
                            API_HASH,
                            "en",
                            Build.MODEL ?: "Android",
                            Build.VERSION.RELEASE ?: "14",
                            "1.0"
                        )
                    )
                } catch (e: Exception) {
                    val msg = e.message.orEmpty()
                    if (!msg.contains("Unexpected setTdlibParameters", ignoreCase = true)) {
                        tdlibParamsSent.set(false)
                        _authError.value = msg
                    }
                }
            }
            is TdApi.AuthorizationStateWaitPhoneNumber -> {
                _authError.value = null
                _authStep.value = AuthStep.Phone
            }
            is TdApi.AuthorizationStateWaitCode -> {
                _authError.value = null
                _authStep.value = AuthStep.Code
            }
            is TdApi.AuthorizationStateWaitPassword -> {
                _authError.value = null
                _authStep.value = AuthStep.Password
            }
            is TdApi.AuthorizationStateWaitEmailAddress -> {
                _authError.value = null
                _authStep.value = AuthStep.Email
            }
            is TdApi.AuthorizationStateWaitEmailCode -> {
                _authError.value = null
                _authStep.value = AuthStep.EmailCode
            }
            is TdApi.AuthorizationStateReady -> {
                _authError.value = null
                _authStep.value = AuthStep.Ready
                loadUserProfile()
                scope.launch {
                    try {
                        send(TdApi.SetAccountTtl(TdApi.AccountTtl(540)))
                    } catch (_: Exception) {
                    }
                }
            }
            is TdApi.AuthorizationStateClosed -> {
                _authError.value = null
                _authStep.value = AuthStep.Loading
                savedMessagesChatId = 0L
                tdlibParamsSent.set(false)
                client = createTdClient()
                ensureConnected()
            }
            else -> {}
        }
    }

    suspend fun sendPhoneNumber(phone: String) {
        _authError.value = null
        try {
            send(TdApi.SetAuthenticationPhoneNumber(phone.trim(), null))
        } catch (e: Exception) {
            _authError.value = e.message ?: "Failed to send phone number"
        }
    }

    suspend fun sendCode(code: String) {
        _authError.value = null
        try {
            send(TdApi.CheckAuthenticationCode(code.trim()))
        } catch (e: Exception) {
            _authError.value = e.message ?: "Invalid verification code"
        }
    }

    suspend fun sendPassword(password: String) {
        _authError.value = null
        try {
            send(TdApi.CheckAuthenticationPassword(password))
        } catch (e: Exception) {
            _authError.value = e.message ?: "Invalid password"
        }
    }

    suspend fun sendEmail(email: String) {
        _authError.value = null
        try {
            send(TdApi.SetAuthenticationEmailAddress(email.trim()))
        } catch (e: Exception) {
            _authError.value = e.message ?: "Failed to send email"
        }
    }

    suspend fun sendEmailCode(code: String) {
        _authError.value = null
        try {
            send(
                TdApi.CheckAuthenticationEmailCode(
                    TdApi.EmailAddressAuthenticationCode(code.trim())
                )
            )
        } catch (e: Exception) {
            _authError.value = e.message ?: "Invalid email code"
        }
    }

    suspend fun logout() {
        try {
            send(TdApi.LogOut())
            savedMessagesChatId = 0L
        } catch (_: Exception) {
        }
    }

    private suspend fun loadUserProfile() {
        try {
            val me = send(TdApi.GetMe())
            val fullName = listOf(me.firstName, me.lastName)
                .filter { it.isNotBlank() }
                .joinToString(" ")
                .ifBlank { me.usernames?.activeUsernames?.firstOrNull() ?: "User" }
            val initials = fullName.split(" ")
                .filter { it.isNotBlank() }
                .take(2)
                .map { it.first().uppercaseChar() }
                .joinToString("")
                .ifBlank { "?" }

            var avatarPath: String? = null
            val smallPhoto = me.profilePhoto?.small
            if (smallPhoto != null) {
                avatarPath = downloadFileSync(smallPhoto.id)
            }

            _userProfile.value = UserProfile(
                id = me.id,
                displayName = fullName,
                initials = initials,
                isPremium = me.isPremium,
                avatarPath = avatarPath
            )
        } catch (_: Exception) {
        }
    }

    private suspend fun ensureSavedMessagesChatId(): Long {
        if (savedMessagesChatId != 0L) return savedMessagesChatId
        val me = send(TdApi.GetMe())
        val chat = send(TdApi.CreatePrivateChat(me.id, false))
        savedMessagesChatId = chat.id
        return chat.id
    }

    suspend fun loadSavedMessagesData(): TelegramSavedData = withContext(Dispatchers.IO) {
        val chatId = ensureSavedMessagesChatId()
        val folders = linkedSetOf("/")
        val folderMarkers = mutableMapOf<String, MutableList<Long>>()
        val files = mutableListOf<TelegramFileItem>()

        var fromMessageId = 0L
        while (true) {
            val history = send(
                TdApi.GetChatHistory(chatId, fromMessageId, 0, 100, false)
            )
            val messages = history.messages
            if (messages.isEmpty()) break

            for (msg in messages) {
                when (val content = msg.content) {
                    is TdApi.MessageText -> {
                        val text = content.text.text
                        if (text.contains(FOLDER_MARKER_TAG)) {
                            val folderPath = parseFolderPath(text)
                            addFolderAndParents(folders, folderPath)
                            folderMarkers.getOrPut(folderPath) { mutableListOf() }.add(msg.id)
                        }
                    }
                    is TdApi.MessageDocument -> {
                        val doc = content.document
                        val caption = content.caption.text
                        val folderPath = parseFolderPath(caption)
                        addFolderAndParents(folders, folderPath)
                        val fileName = doc.fileName.ifBlank { "file_${msg.id}" }
                        val uploadedMillis = msg.date * 1000L
                        val createdMillis = parseCreatedAtMillis(caption) ?: uploadedMillis
                        val item = TelegramFileItem(
                            messageId = msg.id,
                            name = fileName,
                            folderPath = folderPath,
                            size = doc.document.size,
                            dateMillis = createdMillis,
                            fileId = doc.document.id,
                            mimeType = doc.mimeType ?: "application/octet-stream",
                            thumbnailFileId = doc.thumbnail?.file?.id,
                            isPhoto = false,
                            uploadedDateMillis = uploadedMillis,
                            isFavorite = caption.contains(FAVORITE_TAG)
                        )
                        if (item.isImage || item.isVideo) {
                            files.add(item)
                        }
                    }
                    is TdApi.MessagePhoto -> {
                        val photo = content.photo
                        val largest = photo.sizes.maxByOrNull { it.width * it.height }
                        if (largest != null) {
                            val caption = content.caption.text
                            val folderPath = parseFolderPath(caption)
                            addFolderAndParents(folders, folderPath)
                            val uploadedMillis = msg.date * 1000L
                            val createdMillis = parseCreatedAtMillis(caption) ?: uploadedMillis
                            files.add(
                                TelegramFileItem(
                                    messageId = msg.id,
                                    name = "photo_${msg.date}_${msg.id}.jpg",
                                    folderPath = folderPath,
                                    size = largest.photo.size,
                                    dateMillis = createdMillis,
                                    fileId = largest.photo.id,
                                    mimeType = "image/jpeg",
                                    thumbnailFileId = photo.sizes
                                        .sortedBy { it.width * it.height }
                                        .firstOrNull { it.width >= 240 }?.photo?.id
                                        ?: photo.sizes.firstOrNull()?.photo?.id,
                                    isPhoto = true,
                                    uploadedDateMillis = uploadedMillis,
                                    isFavorite = caption.contains(FAVORITE_TAG)
                                )
                            )
                        }
                    }
                    is TdApi.MessageVideo -> {
                        val video = content.video
                        val caption = content.caption.text
                        val folderPath = parseFolderPath(caption)
                        addFolderAndParents(folders, folderPath)
                        val fileName = video.fileName.ifBlank { "video_${msg.id}.mp4" }
                        val uploadedMillis = msg.date * 1000L
                        val createdMillis = parseCreatedAtMillis(caption) ?: uploadedMillis
                        files.add(
                            TelegramFileItem(
                                messageId = msg.id,
                                name = fileName,
                                folderPath = folderPath,
                                size = video.video.size,
                                dateMillis = createdMillis,
                                fileId = video.video.id,
                                mimeType = video.mimeType ?: "video/mp4",
                                thumbnailFileId = video.thumbnail?.file?.id,
                                isPhoto = false,
                                uploadedDateMillis = uploadedMillis,
                                durationSeconds = video.duration,
                                isFavorite = caption.contains(FAVORITE_TAG)
                            )
                        )
                    }
                }
            }

            fromMessageId = messages.last().id
            delay(150)
        }

        TelegramSavedData(
            folders = folders,
            folderMarkerIds = folderMarkers,
            files = files
        )
    }

    suspend fun uploadFile(
        uri: Uri,
        fileName: String,
        folderPath: String,
        createdAtMillis: Long? = null,
        onProgress: (Float) -> Unit
    ) = withContext(Dispatchers.IO) {
        val chatId = ensureSavedMessagesChatId()
        val safeName = fileName.substringAfterLast('/').substringAfterLast('\\').ifBlank { "file" }
        val uploadsRoot = File(tdLibDir, "uploads").apply { mkdirs() }
        val uploadDir = File(uploadsRoot, "${System.currentTimeMillis()}_${java.util.UUID.randomUUID()}").apply { mkdirs() }
        val uploadFile = File(uploadDir, safeName)
        var sentToTdlib = false
        try {
            val sourceUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                uri.authority == android.provider.MediaStore.AUTHORITY
            ) {
                try {
                    android.provider.MediaStore.setRequireOriginal(uri)
                } catch (_: Exception) {
                    uri
                }
            } else uri
            val inputStream = try {
                context.contentResolver.openInputStream(sourceUri)
            } catch (_: Exception) {
                null
            } ?: context.contentResolver.openInputStream(uri)
            inputStream?.use { input ->
                FileOutputStream(uploadFile).use { output ->
                    input.copyTo(output)
                }
            } ?: throw IllegalStateException("Cannot open selected file")

            val norm = normalizeFolderPath(folderPath)
            val captionLines = mutableListOf("$FOLDER_PREFIX$norm")
            if (createdAtMillis != null && createdAtMillis > 0L) {
                captionLines.add("$CREATED_AT_PREFIX$createdAtMillis")
            }
            captionLines.add(HBACKUP_TAG)
            val captionText = captionLines.joinToString("\n")
            val inputFile = TdApi.InputFileLocal(uploadFile.absolutePath)

            val msg = send(
                TdApi.SendMessage(
                    chatId,
                    null,
                    null,
                    null,
                    null,
                    TdApi.InputMessageDocument(
                        TdApi.InputDocument(inputFile, null, true),
                        TdApi.FormattedText(captionText, emptyArray())
                    )
                )
            )
            sentToTdlib = true

            val docFileId = (msg.content as? TdApi.MessageDocument)?.document?.document?.id
            try {
                if (docFileId != null) {
                    var done = false
                    val unregister = observeFile(docFileId) { file ->
                        val total = (if (file.size > 0L) file.size else file.expectedSize).coerceAtLeast(1L)
                        val uploaded = file.remote.uploadedSize
                        onProgress((uploaded.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                        if (file.remote.isUploadingCompleted) {
                            done = true
                        }
                    }
                    try {
                        while (!done) {
                            val f = send(TdApi.GetFile(docFileId))
                            if (f.remote.isUploadingCompleted) break
                            val total = (if (f.size > 0L) f.size else f.expectedSize).coerceAtLeast(1L)
                            onProgress((f.remote.uploadedSize.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                            delay(200)
                        }
                    } finally {
                        unregister()
                    }
                }
                delay(400)
                onProgress(1f)
            } catch (e: CancellationException) {
                scope.launch {
                    try {
                        send(TdApi.DeleteMessages(chatId, longArrayOf(msg.id), true))
                    } catch (_: Exception) {
                    }
                }
                uploadDir.deleteRecursively()
                throw e
            }
        } finally {
            if (!sentToTdlib) {
                uploadDir.deleteRecursively()
            }
        }
    }

    suspend fun downloadFileSync(
        fileId: Int,
        priority: Int = 32,
        onProgress: ((Long, Long) -> Unit)? = null
    ): String? = withContext(Dispatchers.IO) {
        var unregister: (() -> Unit)? = null
        var completed = false
        try {
            var initial = send(TdApi.GetFile(fileId))
            val initialTotal = (if (initial.size > 0L) initial.size else initial.expectedSize).coerceAtLeast(1L)
            val initialLocalFile = if (initial.local.path.isNotEmpty()) File(initial.local.path) else null
            if (initial.local.isDownloadingCompleted && initialLocalFile != null && initialLocalFile.exists() && initialLocalFile.length() > 0L) {
                onProgress?.invoke(initialTotal, initialTotal)
                return@withContext initial.local.path
            }

            if (initial.local.isDownloadingCompleted || (initialLocalFile != null && !initialLocalFile.exists())) {
                try {
                    send(TdApi.DeleteFile(fileId))
                    initial = send(TdApi.GetFile(fileId))
                } catch (_: Exception) {
                }
            }

            onProgress?.invoke(initial.local.downloadedSize, initialTotal)
            send(TdApi.DownloadFile(fileId, priority, 0, 0, false))

            var resultPath: String? = null
            unregister = observeFile(fileId) { file ->
                val total = (if (file.size > 0L) file.size else file.expectedSize).coerceAtLeast(1L)
                onProgress?.invoke(file.local.downloadedSize, total)
                if (file.local.isDownloadingCompleted && file.local.path.isNotEmpty() && File(file.local.path).exists()) {
                    resultPath = file.local.path
                    completed = true
                }
            }

            while (!completed) {
                val f = send(TdApi.GetFile(fileId))
                val total = (if (f.size > 0L) f.size else f.expectedSize).coerceAtLeast(1L)
                if (f.local.isDownloadingCompleted && f.local.path.isNotEmpty() && File(f.local.path).exists()) {
                    resultPath = f.local.path
                    completed = true
                    onProgress?.invoke(total, total)
                    break
                }
                onProgress?.invoke(f.local.downloadedSize, total)
                delay(120)
            }
            resultPath
        } catch (e: CancellationException) {
            if (!completed) {
                cancelDownload(fileId)
            }
            throw e
        } catch (_: Exception) {
            null
        } finally {
            unregister?.invoke()
        }
    }

    suspend fun moveFileToFolder(
        messageId: Long,
        targetFolderPath: String,
        createdAtMillis: Long? = null,
        isFavorite: Boolean = false
    ) = withContext(Dispatchers.IO) {
        val chatId = ensureSavedMessagesChatId()
        val norm = normalizeFolderPath(targetFolderPath)
        val captionLines = mutableListOf("$FOLDER_PREFIX$norm")
        if (createdAtMillis != null && createdAtMillis > 0L) {
            captionLines.add("$CREATED_AT_PREFIX$createdAtMillis")
        }
        if (isFavorite) {
            captionLines.add(FAVORITE_TAG)
        }
        captionLines.add(HBACKUP_TAG)
        val caption = captionLines.joinToString("\n")
        send(
            TdApi.EditMessageCaption(
                chatId,
                messageId,
                null,
                TdApi.FormattedText(caption, emptyArray()),
                false
            )
        )
    }

    suspend fun setFavorite(
        messageId: Long,
        folderPath: String,
        createdAtMillis: Long?,
        isFavorite: Boolean
    ) = moveFileToFolder(messageId, folderPath, createdAtMillis, isFavorite)

    suspend fun deleteMessages(messageIds: List<Long>) {
        if (messageIds.isEmpty()) return
        val chatId = ensureSavedMessagesChatId()
        messageIds.distinct().chunked(100).forEach { batch ->
            send(TdApi.DeleteMessages(chatId, batch.toLongArray(), true))
        }
    }
}
