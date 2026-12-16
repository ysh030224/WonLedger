package com.fincoach.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import org.json.JSONArray
import org.json.JSONObject

class PaymentNotificationListener : NotificationListenerService() {

    companion object {
        const val ACTION_PAYMENT_DETECTED = "com.fincoach.app.PAYMENT_DETECTED"
        const val PREFS_NAME = "fincoach_bg_queue"
        const val KEY_PENDING = "pending_payments"
        const val PREFS_SETTINGS = "fincoach_settings"
        const val KEY_SELF_ALIASES = "self_transfer_aliases"
        private const val CHANNEL_ID = "fincoach_realtime_channel"

        private val processor = PaymentNotificationProcessor()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (sbn.packageName == packageName) return
        if (sbn.isOngoing) return
        val notification = sbn.notification ?: return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if (sbn.packageName !in PaymentNotificationProcessor.TARGET_PACKAGES) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()
        val linesText = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.joinToString(" ") { it.toString() }.orEmpty()

        val primaryBody = when {
            bigText.isNotBlank() -> bigText
            text.isNotBlank() -> text
            linesText.isNotBlank() -> linesText
            else -> title
        }
        val timestamp = if (sbn.postTime > 0L) sbn.postTime else System.currentTimeMillis()
        val aliases = loadSelfAliases()

        val event = processor.process(
            RawPushNotification(
                packageName = sbn.packageName,
                title = title,
                body = primaryBody,
                subText = subText,
                timestamp = timestamp
            ),
            aliases
        ) ?: return

        saveToPendingQueue(event)
        showCoachPushBanner(event)

        val intent = Intent(ACTION_PAYMENT_DETECTED).apply {
            setPackage(packageName)
            putExtra("type", event.type)
            putExtra("merchant", event.merchant)
            putExtra("amount", event.amount)
            putExtra("category", event.category)
            putExtra("installments", event.installments)
            putExtra("timestamp", event.timestamp)
            putExtra("eventId", event.eventId)
            putExtra("replaceEventId", event.replaceEventId)
            putExtra("pushTitle", event.pushTitle)
            putExtra("pushBody", event.pushBody)
        }
        sendBroadcast(intent)
    }

    private fun loadSelfAliases(): Set<String> {
        val prefs = getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_SELF_ALIASES, "").orEmpty()
        if (raw.isBlank()) return emptySet()
        return raw.split(',', '\n', ';')
            .map { it.trim() }
            .filter { it.length >= 2 }
            .toSet()
    }

    @Synchronized
    private fun saveToPendingQueue(event: ProcessedEvent) {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existingArr = try { JSONArray(prefs.getString(KEY_PENDING, "[]")) } catch (e: Exception) { JSONArray() }
        val existingList = mutableListOf<ProcessedEvent>()
        for (i in 0 until existingArr.length()) {
            val obj = existingArr.optJSONObject(i) ?: continue
            existingList.add(
                ProcessedEvent(
                    eventId = obj.optString("eventId", ""),
                    notificationId = obj.optInt("notificationId", 0),
                    type = obj.optString("type", "expense"),
                    merchant = obj.optString("merchant", "카드 결제"),
                    amount = obj.optInt("amount", 0),
                    category = obj.optString("category", "식비"),
                    installments = obj.optInt("installments", 0),
                    timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                    isRecharge = obj.optBoolean("isRecharge", false),
                    replaceEventId = obj.optString("replaceEventId", ""),
                    pushTitle = obj.optString("pushTitle", ""),
                    pushBody = obj.optString("pushBody", "")
                )
            )
        }
        val merged = processor.mergePendingEvents(existingList, event)
        val nextArr = JSONArray()
        for (item in merged) {
            nextArr.put(JSONObject().apply {
                put("eventId", item.eventId)
                put("notificationId", item.notificationId)
                put("type", item.type)
                put("merchant", item.merchant)
                put("amount", item.amount)
                put("category", item.category)
                put("installments", item.installments)
                put("timestamp", item.timestamp)
                put("isRecharge", item.isRecharge)
                put("replaceEventId", item.replaceEventId)
                put("pushTitle", item.pushTitle)
                put("pushBody", item.pushBody)
            })
        }
        prefs.edit().putString(KEY_PENDING, nextArr.toString()).apply()
    }

    private fun showCoachPushBanner(event: ProcessedEvent) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL_ID, "원렛저 실시간 감지", NotificationManager.IMPORTANCE_HIGH)
            nm.createNotificationChannel(ch)
        }
        val openIntent = Intent(this, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP }
        val pi = PendingIntent.getActivity(this, 0, openIntent, PendingIntent.FLAG_IMMUTABLE)

        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(event.pushTitle)
            .setContentText(event.pushBody)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        nm.notify(event.notificationId, notif)
    }
}
