package org.cashero.ai.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import org.cashero.ai.CasheroApplication
import org.cashero.ai.data.NotificationHelper
import org.cashero.ai.domain.FinanceEngine
import org.cashero.ai.domain.MoneyUtils
import java.time.LocalDate
import java.util.concurrent.TimeUnit

class CasheroReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? CasheroApplication ?: return Result.success()
        val settings = app.preferences.settings.first()
        if (!settings.notificationsEnabled) return Result.success()

        val workspace = app.repository.observeWorkspace(isDemo = false).first()
        val today = LocalDate.now()
        val monthKey = MoneyUtils.currentMonthKey()

        if (settings.notifyRecurringDue) {
            val dueRules = workspace.recurring.filter { rule ->
                rule.lastLoggedMonthKey != monthKey && rule.dayOfMonth <= today.dayOfMonth + 2
            }
            if (dueRules.isNotEmpty()) {
                val names = dueRules.take(2).joinToString(", ") { it.name }
                val extra = if (dueRules.size > 2) " +${dueRules.size - 2} more" else ""
                NotificationHelper.postNotification(
                    applicationContext,
                    NotificationHelper.CHANNEL_RECURRING,
                    ("bg_rec_due_$monthKey").hashCode(),
                    "Recurring Bills Due",
                    "$names$extra scheduled soon. Tap to review.",
                    targetAction = NotificationHelper.ACTION_RECURRING,
                )
            }

            val overdue = workspace.invoices.filter { inv ->
                inv.status != "cancelled" && inv.dueDate < today.toString() &&
                    FinanceEngine.getInvoiceBalances(inv).outstandingMinor > 0L
            }
            if (overdue.isNotEmpty()) {
                NotificationHelper.postNotification(
                    applicationContext,
                    NotificationHelper.CHANNEL_RECURRING,
                    ("bg_inv_overdue_$today").hashCode(),
                    "${overdue.size} Overdue Invoice${if (overdue.size > 1) "s" else ""}",
                    "Unpaid invoices are past due. Tap to follow up.",
                    targetAction = NotificationHelper.ACTION_FREELANCER,
                )
            }
        }

        if (settings.notifyDailyReminder) {
            val todayIso = today.toString()
            val loggedToday = workspace.expenses.any { it.date == todayIso }
            val currentHour = java.time.LocalTime.now().hour
            if (!loggedToday && currentHour >= 18) {
                val streak = FinanceEngine.computeLoggingStreakDays(workspace.expenses, today)
                val msg = if (streak > 0) {
                    "Keep your $streak-day logging streak alive. Tap to log today's expenses."
                } else {
                    "No expenses logged yet today. Tap to quickly track your spending."
                }
                NotificationHelper.postNotification(
                    applicationContext,
                    NotificationHelper.CHANNEL_CHECKIN,
                    ("bg_daily_streak_$todayIso").hashCode(),
                    if (streak > 0) "$streak-Day Streak Reminder" else "Daily Expense Check-In",
                    msg,
                    targetAction = NotificationHelper.ACTION_QUICK_ADD,
                )
            }
        }

        if (settings.notifyWeeklyCheckin && today.dayOfWeek.value == 1) { // Mondays
            val exps = FinanceEngine.monthExpenses(workspace, monthKey)
            val spent = exps.sumOf { it.amountMinor }
            val income = FinanceEngine.monthIncomeMinor(workspace, monthKey)
            val health = FinanceEngine.computeFinancialHealthResult(exps, income)
            val healthPart = health.score?.let { "Health score $it/100." } ?: "Add income to unlock health score."
            NotificationHelper.postNotification(
                applicationContext,
                NotificationHelper.CHANNEL_CHECKIN,
                ("bg_weekly_$monthKey-${today.dayOfYear / 7}").hashCode(),
                "Weekly Cashero Check-In",
                "Spent ${MoneyUtils.formatMinor(spent, settings.currency)} this month · $healthPart",
                targetAction = NotificationHelper.ACTION_INTEL,
            )
        }

        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "cashero_daily_reminders"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<CasheroReminderWorker>(12, TimeUnit.HOURS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
