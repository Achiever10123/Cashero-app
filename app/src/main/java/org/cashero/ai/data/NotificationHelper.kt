package org.cashero.ai.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import org.cashero.ai.MainActivity
import org.cashero.ai.R

object NotificationHelper {
    const val CHANNEL_BUDGET = "cashero_budget_alerts"
    const val CHANNEL_SPENDING = "cashero_unusual_spending"
    const val CHANNEL_RECURRING = "cashero_recurring_reminders"
    const val CHANNEL_GOALS = "cashero_goals_payouts"
    const val CHANNEL_CHECKIN = "cashero_weekly_checkin"
    const val CHANNEL_IMPORTS = "cashero_statement_imports"

    const val ACTION_BUDGET_ALERTS = "org.cashero.ai.ACTION_BUDGET_ALERTS"
    const val ACTION_RECURRING = "org.cashero.ai.ACTION_RECURRING"
    const val ACTION_FREELANCER = "org.cashero.ai.ACTION_FREELANCER"
    const val ACTION_GOALS = "org.cashero.ai.ACTION_GOALS"
    const val ACTION_DEBTS = "org.cashero.ai.ACTION_DEBTS"
    const val ACTION_HISTORY = "org.cashero.ai.ACTION_HISTORY"
    const val ACTION_QUICK_ADD = "org.cashero.ai.ACTION_QUICK_ADD"
    const val ACTION_INTEL = "org.cashero.ai.ACTION_INTEL"
    const val ACTION_REVIEW_IMPORTS = "org.cashero.ai.ACTION_REVIEW_IMPORTS"

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channels = listOf(
            NotificationChannel(
                CHANNEL_BUDGET,
                "Budget & Category Limits",
                NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "Alerts when overall or category spending reaches warning or exceeded limits." },
            NotificationChannel(
                CHANNEL_SPENDING,
                "Unusual Spending",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "Alerts when a transaction is significantly higher than your typical amount." },
            NotificationChannel(
                CHANNEL_RECURRING,
                "Recurring Bills & Invoices",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "Reminders for upcoming subscriptions, recurring expenses, and overdue invoices." },
            NotificationChannel(
                CHANNEL_GOALS,
                "Goals & Payouts",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "Milestone notifications when you reach savings goals or log payouts." },
            NotificationChannel(
                CHANNEL_CHECKIN,
                "Weekly Check-In",
                NotificationManager.IMPORTANCE_LOW
            ).apply { description = "Optional weekly summary and financial health reminders." },
            NotificationChannel(
                CHANNEL_IMPORTS,
                "Statement Imports",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "Alerts when background bank statement parsing finishes and is ready to review." },
        )
        manager.createNotificationChannels(channels)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun postNotification(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        message: String,
        highPriority: Boolean = false,
        targetAction: String? = null,
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        createChannels(context)

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (!targetAction.isNullOrBlank()) {
                action = targetAction
            }
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(if (highPriority) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        return runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
            true
        }.getOrDefault(false)
    }
}
