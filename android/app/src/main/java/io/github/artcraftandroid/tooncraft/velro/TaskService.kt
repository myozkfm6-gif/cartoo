package io.github.artcraftandroid.tooncraft.velro

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * خدمة أمامية خفيفة: تبقي التطبيق حيّاً أثناء وجود مهمة جارية (إجابة أدومي أو رسم)، وتتوقف فور انتهاء
 * آخر مهمة. لا تحتفظ بأي حالة؛ الحالة كلها في [TaskCenter].
 */
class TaskService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var watcher: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel()
        val n = notification(TaskCenter.tasks.value.firstOrNull { it.active }?.title ?: "مهمة")
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(NOTE_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            else startForeground(NOTE_ID, n)
        } catch (e: Exception) {
            ErrorCenter.record("المهام", "خدمة الخلفية", Severity.WARNING, "رفض النظام تشغيل الخدمة الأمامية: ${e.message}", e)
            stopSelf()
            return START_NOT_STICKY
        }
        if (watcher == null) {
            watcher = scope.launch {
                TaskCenter.tasks.collect { list ->
                    val running = list.filter { it.active }
                    if (running.isEmpty()) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    } else {
                        val first = running.first()
                        val manager = getSystemService(NotificationManager::class.java)
                        manager?.notify(NOTE_ID, notification(first.title + if (running.size > 1) " (+${running.size - 1})" else "", first.progress))
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < 26) return
        val m = getSystemService(NotificationManager::class.java) ?: return
        if (m.getNotificationChannel(CHANNEL) == null) {
            m.createNotificationChannel(NotificationChannel(CHANNEL, "مهام ڤيلرو", NotificationManager.IMPORTANCE_LOW))
        }
    }

    private fun notification(title: String, progress: Float = 0f): Notification {
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL) else @Suppress("DEPRECATION") Notification.Builder(this)
        b.setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("استوديو ڤيلرو")
            .setContentText(title)
            .setOngoing(true)
        if (progress > 0f) b.setProgress(100, (progress * 100).toInt().coerceIn(0, 100), false)
        return b.build()
    }

    private companion object {
        const val CHANNEL = "velro_tasks"
        const val NOTE_ID = 4101
    }
}
