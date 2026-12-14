package io.github.mengwoods.dailykit

import android.app.*
import android.content.Context
import androidx.work.*
import java.time.*
import java.util.concurrent.TimeUnit

fun Context.schedule(e: Entry) {
    val manager = WorkManager.getInstance(this)
    val delay = if (e.flag) LocalDate.parse(e.day).atTime(LocalTime.parse(e.start.ifEmpty { "09:00" }))
        .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() - System.currentTimeMillis() else 0
    if (delay <= 0) {
        manager.cancelUniqueWork(e.id)
        return
    }
    val request = OneTimeWorkRequestBuilder<Reminder>()
        .setInputData(workDataOf("id" to e.id)).setInitialDelay(delay, TimeUnit.MILLISECONDS).build()
    manager.enqueueUniqueWork(e.id, ExistingWorkPolicy.REPLACE, request)
}

class Reminder(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext as Kit
        val e = ctx.dao.find(inputData.getString("id") ?: return Result.failure()) ?: return Result.success()
        val manager = ctx.getSystemService(NotificationManager::class.java)
        if (e.flag && e.kind == "event" && manager.areNotificationsEnabled()) {
            manager.createNotificationChannel(NotificationChannel("events", "Events", NotificationManager.IMPORTANCE_DEFAULT))
            manager.notify(e.id, 1, Notification.Builder(ctx, "events").setSmallIcon(R.drawable.icon)
                .setContentTitle(e.title).setContentText(e.day + " " + e.start)
                .setContentIntent(PendingIntent.getActivity(ctx, 0, android.content.Intent(ctx, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE)).setAutoCancel(true).build())
        }
        return Result.success()
    }
}
