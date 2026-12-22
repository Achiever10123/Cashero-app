package org.cashero.ai

import android.app.Application
import org.cashero.ai.data.CasheroDatabase
import org.cashero.ai.data.CasheroRepository
import org.cashero.ai.data.PreferencesRepository

class CasheroApplication : Application() {
    val database: CasheroDatabase by lazy { CasheroDatabase.getInstance(this) }
    val repository: CasheroRepository by lazy { CasheroRepository(database.workspaceDao()) }
    val preferences: PreferencesRepository by lazy { PreferencesRepository(this) }
}
