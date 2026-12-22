package dev.harbroi.memories.telegram

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import org.drinkless.tdlib.TdApi
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.atomic.AtomicReference

@OptIn(UnstableApi::class)
class TelegramDataSource(
    private val service: TelegramService,
    private val fileId: Int,
    private val knownFileSize: Long,
    private val onProgress: ((Long, Long) -> Unit)? = null
) : BaseDataSource(/* isNetwork = */ true) {

    private var uri: Uri? = null
    private var position: Long = 0L
    private var bytesRemaining: Long = 0L
    private var totalSize: Long = knownFileSize
    private var randomAccessFile: RandomAccessFile? = null
    private var openedPath: String? = null
    private var unregisterListener: (() -> Unit)? = null
    private val latestFile = AtomicReference<TdApi.File?>(null)
    private val waitLock = Object()

    @Volatile
    private var closed = false
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        closed = false
        transferInitializing(dataSpec)

        var initial = service.getFileBlocking(fileId)
            ?: throw IOException("Unable to inspect Telegram file $fileId")

        if ((initial.local.isDownloadingCompleted || initial.local.path.isNotEmpty()) &&
            (initial.local.path.isEmpty() || !File(initial.local.path).exists())
        ) {
            service.deleteLocalFileBlocking(fileId)
            initial = service.getFileBlocking(fileId) ?: initial
        }
        latestFile.set(initial)

        totalSize = when {
            initial.size > 0L -> initial.size
            initial.expectedSize > 0L -> initial.expectedSize
            else -> knownFileSize
        }
        onProgress?.invoke(initial.local.downloadedSize, totalSize.coerceAtLeast(1L))

        position = dataSpec.position
        if (totalSize > 0L && position >= totalSize) {
            bytesRemaining = 0L
            opened = true
            transferStarted(dataSpec)
            return 0L
        }

        bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            if (totalSize > 0L) minOf(dataSpec.length, totalSize - position) else dataSpec.length
        } else {
            if (totalSize > 0L) totalSize - position else C.LENGTH_UNSET.toLong()
        }

        unregisterListener = service.observeFile(fileId) { file ->
            latestFile.set(file)
            val resolvedTotal = when {
                file.size > 0L -> file.size
                file.expectedSize > 0L -> file.expectedSize
                else -> totalSize
            }.coerceAtLeast(1L)
            onProgress?.invoke(file.local.downloadedSize, resolvedTotal)
            synchronized(waitLock) {
                waitLock.notifyAll()
            }
        }

        ensureRangeRequested(initial, position)

        opened = true
        transferStarted(dataSpec)
        return bytesRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT

        val maxToRead = if (bytesRemaining == C.LENGTH_UNSET.toLong()) {
            length
        } else {
            minOf(length.toLong(), bytesRemaining).toInt()
        }

        var lastRequestTime = 0L
        while (!closed) {
            if (Thread.currentThread().isInterrupted) {
                throw IOException("Interrupted while reading Telegram stream")
            }

            val file = latestFile.get() ?: service.getFileBlocking(fileId)?.also { latestFile.set(it) }
            if (file != null) {
                val available = availableBytesAt(file, position)
                if (available > 0L && file.local.path.isNotEmpty()) {
                    try {
                        val raf = ensureRaf(file.local.path)
                        val toRead = minOf(maxToRead.toLong(), available).toInt()
                        raf.seek(position)
                        val readCount = raf.read(buffer, offset, toRead)
                        if (readCount > 0) {
                            position += readCount
                            if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
                                bytesRemaining -= readCount
                            }
                            bytesTransferred(readCount)
                            return readCount
                        }
                        if (file.local.isDownloadingCompleted) {
                            return C.RESULT_END_OF_INPUT
                        }
                    } catch (_: FileNotFoundException) {
                        service.deleteLocalFileBlocking(fileId)
                        service.requestFileRange(fileId, position, 0L, priority = 32)
                        lastRequestTime = System.currentTimeMillis()
                    }
                } else {
                    val now = System.currentTimeMillis()
                    if (now - lastRequestTime > 1200L || !file.local.isDownloadingActive) {
                        ensureRangeRequested(file, position)
                        lastRequestTime = now
                    }
                }
            }

            synchronized(waitLock) {
                if (!closed) {
                    try {
                        waitLock.wait(150L)
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                        throw IOException("Interrupted while waiting for Telegram chunk")
                    }
                }
            }

            service.getFileBlocking(fileId)?.let { latestFile.set(it) }
        }

        return C.RESULT_END_OF_INPUT
    }

    private fun availableBytesAt(file: TdApi.File, pos: Long): Long {
        val local = file.local
        if (local.path.isEmpty()) return 0L
        val diskFile = File(local.path)
        if (!diskFile.exists()) return 0L
        if (local.isDownloadingCompleted) {
            val effectiveSize = if (totalSize > 0L) totalSize else diskFile.length()
            return (effectiveSize - pos).coerceAtLeast(0L)
        }
        val start = local.downloadOffset
        val end = start + local.downloadedPrefixSize
        return if (pos in start until end) (end - pos) else 0L
    }

    private fun ensureRangeRequested(file: TdApi.File, pos: Long) {
        val local = file.local
        if (local.isDownloadingCompleted) {
            if (local.path.isNotEmpty() && File(local.path).exists()) return
            service.deleteLocalFileBlocking(fileId)
            service.requestFileRange(fileId, pos, 0L, priority = 32)
            return
        }
        val start = local.downloadOffset
        val end = start + local.downloadedPrefixSize
        val needsNewRange = !local.isDownloadingActive ||
            pos < start ||
            pos > end + 512 * 1024L
        if (needsNewRange) {
            service.requestFileRange(fileId, pos, 0L, priority = 32)
        }
    }

    private fun ensureRaf(path: String): RandomAccessFile {
        val existing = randomAccessFile
        if (existing != null && openedPath == path) return existing
        try {
            existing?.close()
        } catch (_: Exception) {
        }
        return RandomAccessFile(path, "r").also {
            randomAccessFile = it
            openedPath = path
        }
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        closed = true
        synchronized(waitLock) {
            waitLock.notifyAll()
        }
        unregisterListener?.invoke()
        unregisterListener = null
        try {
            randomAccessFile?.close()
        } catch (_: Exception) {
        }
        randomAccessFile = null
        openedPath = null
        uri = null
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    class Factory(
        private val service: TelegramService,
        private val fileId: Int,
        private val knownFileSize: Long,
        private val onProgress: ((Long, Long) -> Unit)? = null
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            TelegramDataSource(service, fileId, knownFileSize, onProgress)
    }
}
