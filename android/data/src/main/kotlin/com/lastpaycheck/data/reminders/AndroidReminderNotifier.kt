package com.lastpaycheck.data.reminders

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import com.lastpaycheck.data.R
import com.lastpaycheck.domain.model.AppLanguage
import com.lastpaycheck.domain.repository.NotificationAccess
import java.util.Locale

class AndroidReminderNotifier(private val context: Context) : ReminderNotifier {
    private val manager = context.getSystemService(NotificationManager::class.java)

    override fun access(): NotificationAccess {
        val permission = Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        val allowed = permission && manager.areNotificationsEnabled() &&
            manager.getNotificationChannel(CHANNEL_ID)?.importance !=
            NotificationManager.IMPORTANCE_NONE
        return NotificationAccess(permission, allowed)
    }

    override fun post(language: AppLanguage) {
        if (!access().deliveryAllowed) return
        val localized = when (language) {
            AppLanguage.SYSTEM -> context
            else -> context.createConfigurationContext(
                Configuration(context.resources.configuration).apply {
                    setLocales(
                        LocaleList(
                            Locale.forLanguageTag(
                                if (language == AppLanguage.RUSSIAN) "ru" else "en"
                            )
                        )
                    )
                }
            )
        }
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                localized.getString(R.string.reminder_channel),
                NotificationManager.IMPORTANCE_DEFAULT
            )
        )
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pending = PendingIntent.getActivity(
            context,
            22,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.reminder_notification)
            .setContentTitle("LAST PAYCHECK")
            .setContentText(localized.getString(R.string.reminder_notification_text))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        try {
            manager.notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            Unit
        }
    }

    override fun cancel() {
        manager.cancel(NOTIFICATION_ID)
    }

    companion object {
        const val CHANNEL_ID = "game_return_reminders"
        const val NOTIFICATION_ID = 2201
    }
}
