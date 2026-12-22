package dev.harbroi.memories.sync

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import dev.harbroi.memories.R
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

object UploadCancelBus {
    private val _events = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val events = _events.asSharedFlow()

    fun triggerCancel() {
        _events.tryEmit(Unit)
    }
}

class UploadCancelReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        UploadCancelBus.triggerCancel()
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = NotificationCompat.Builder(context, "memories_uploads")
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Upload cancelled")
            .setContentText("Backup was cancelled")
            .setOngoing(false)
            .setAutoCancel(true)
            .setProgress(0, 0, false)
            .build()
        manager.notify(1001, notification)
    }
}
