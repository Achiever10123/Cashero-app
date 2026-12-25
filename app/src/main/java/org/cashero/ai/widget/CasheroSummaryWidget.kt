package org.cashero.ai.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import org.cashero.ai.MainActivity
import org.cashero.ai.R
import org.cashero.ai.domain.MoneyUtils

class CasheroSummaryWidget : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val hidden = prefs.getBoolean(KEY_HIDDEN, false)
        val spent = if (hidden) "Hidden" else (prefs.getString(KEY_SPENT, "$0.00") ?: "$0.00")
        val budget = if (hidden) "Amounts hidden for privacy" else (prefs.getString(KEY_BUDGET, "Tap to track spending") ?: "Tap to track spending")
        val month = prefs.getString(KEY_MONTH, MoneyUtils.monthLabel(MoneyUtils.currentMonthKey()))
            ?: "This Month"
        appWidgetIds.forEach { id ->
            appWidgetManager.updateAppWidget(id, buildViews(context, spent, budget, month))
        }
    }

    companion object {
        private const val PREFS_NAME = "cashero_widget_prefs"
        private const val KEY_SPENT = "spent_text"
        private const val KEY_BUDGET = "budget_text"
        private const val KEY_MONTH = "month_text"
        private const val KEY_HIDDEN = "privacy_hidden"

        const val ACTION_INTEL = "org.cashero.ai.ACTION_INTEL"
        const val ACTION_QUICK_ADD = "org.cashero.ai.ACTION_QUICK_ADD"
        const val ACTION_SCAN = "org.cashero.ai.ACTION_SCAN"
        const val ACTION_SETTINGS = "org.cashero.ai.ACTION_SETTINGS"

        fun updateSummary(
            context: Context,
            spentMinor: Long,
            monthlyBudgetMinor: Long?,
            currency: String,
            monthKey: String,
            hideBalances: Boolean = false,
        ) {
            val spentText = "${MoneyUtils.formatMinor(spentMinor, currency)} spent"
            val budgetText = if (monthlyBudgetMinor != null && monthlyBudgetMinor > 0L) {
                val rem = monthlyBudgetMinor - spentMinor
                if (rem >= 0) "${MoneyUtils.formatMinor(rem, currency)} left of ${MoneyUtils.formatMinor(monthlyBudgetMinor, currency)}"
                else "${MoneyUtils.formatMinor(-rem, currency)} over budget"
            } else {
                "No monthly limit set"
            }
            val monthText = MoneyUtils.monthLabel(monthKey)

            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putString(KEY_SPENT, spentText)
                .putString(KEY_BUDGET, budgetText)
                .putString(KEY_MONTH, monthText)
                .putBoolean(KEY_HIDDEN, hideBalances)
                .apply()

            val displaySpent = if (hideBalances) "Hidden" else spentText
            val displayBudget = if (hideBalances) "Amounts hidden for privacy" else budgetText

            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, CasheroSummaryWidget::class.java))
            if (ids.isNotEmpty()) {
                val views = buildViews(context, displaySpent, displayBudget, monthText)
                ids.forEach { manager.updateAppWidget(it, views) }
            }
        }

        private fun buildViews(
            context: Context,
            spent: String,
            budget: String,
            month: String,
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_cashero_summary)
            views.setTextViewText(R.id.widget_spent, spent)
            views.setTextViewText(R.id.widget_budget, budget)
            views.setTextViewText(R.id.widget_month, month)

            val openAppIntent = Intent(context, MainActivity::class.java)
            val openPending = PendingIntent.getActivity(
                context, 100, openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openPending)

            val addIntent = Intent(context, MainActivity::class.java).setAction(ACTION_QUICK_ADD)
            val addPending = PendingIntent.getActivity(
                context, 101, addIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_btn_add, addPending)

            val aiIntent = Intent(context, MainActivity::class.java).setAction(ACTION_INTEL)
            val aiPending = PendingIntent.getActivity(
                context, 102, aiIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_btn_ai, aiPending)

            return views
        }
    }
}
