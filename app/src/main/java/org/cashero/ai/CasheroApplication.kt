package org.cashero.ai

import android.app.Application
import org.cashero.ai.data.CasheroDatabase
import org.cashero.ai.data.CasheroRepository
import org.cashero.ai.data.NotificationHelper
import org.cashero.ai.data.PreferencesRepository
import org.cashero.ai.work.CasheroReminderWorker

class CasheroApplication : Application() {
    val database: CasheroDatabase by lazy { CasheroDatabase.getInstance(this) }
    val repository: CasheroRepository by lazy {
        CasheroRepository(
            dao = database.workspaceDao(),
            syncOpDao = database.pendingSyncOpDao(),
        )
    }
    val preferences: PreferencesRepository by lazy { PreferencesRepository(this) }

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createChannels(this)
        CasheroReminderWorker.schedule(this)
    }
}
