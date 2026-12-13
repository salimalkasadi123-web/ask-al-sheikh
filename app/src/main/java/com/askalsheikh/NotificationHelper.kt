package com.askalsheikh

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat

class NotificationHelper(private val context: Context) {

    companion object {
        const val CHANNEL_SERVICE_ID = "ask_sheikh_service"
        const val CHANNEL_ALERT_ID = "ask_sheikh_new_question"
        const val SERVICE_NOTIFICATION_ID = 1001
        const val ALERT_NOTIFICATION_ID = 1002
    }

    private val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        createChannels()
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val serviceChannel = NotificationChannel(
                CHANNEL_SERVICE_ID,
                "خدمة خادم اسأل الشيخ",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "إشعار دائم يظهر حالة الخادم وعدد الأسئلة"
            }

            val alertChannel = NotificationChannel(
                CHANNEL_ALERT_ID,
                "تنبيه سؤال جديد",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "تنبيه صوتي قصير عند وصول سؤال جديد"
            }

            manager.createNotificationChannel(serviceChannel)
            manager.createNotificationChannel(alertChannel)
        }
    }

    fun buildServiceNotification(questionCount: Int, url: String): Notification {
        val openIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(context, CHANNEL_SERVICE_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("اسأل الشيخ — الخادم يعمل")
            .setContentText("الأسئلة المستلمة: $questionCount | الرابط: $url")
            .setOngoing(true)
            .setContentIntent(openIntent)
            .build()
    }

    fun updateServiceNotification(questionCount: Int, url: String) {
        manager.notify(SERVICE_NOTIFICATION_ID, buildServiceNotification(questionCount, url))
    }

    fun notifyNewQuestion(totalCount: Int) {
        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERT_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setContentTitle("وصل سؤال جديد")
            .setContentText("إجمالي الأسئلة المستلمة: $totalCount")
            .setSound(soundUri)
            .setAutoCancel(true)
            .build()

        manager.notify(ALERT_NOTIFICATION_ID, notification)
    }
}
