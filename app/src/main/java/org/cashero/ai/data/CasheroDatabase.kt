package org.cashero.ai.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "workspace_records",
    primaryKeys = ["collection", "recordId", "isDemo"]
)
data class WorkspaceRecordEntity(
    val collection: String,
    val recordId: String,
    val isDemo: Boolean,
    val payloadJson: String,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Dao
interface WorkspaceDao {
    @Query("SELECT * FROM workspace_records WHERE isDemo = :isDemo ORDER BY updatedAt DESC")
    fun observeRecords(isDemo: Boolean): Flow<List<WorkspaceRecordEntity>>

    @Query("SELECT * FROM workspace_records WHERE collection = :collection AND isDemo = :isDemo")
    suspend fun getRecordsByCollection(collection: String, isDemo: Boolean): List<WorkspaceRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecord(record: WorkspaceRecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(records: List<WorkspaceRecordEntity>)

    @Query("DELETE FROM workspace_records WHERE collection = :collection AND recordId = :recordId AND isDemo = :isDemo")
    suspend fun deleteRecord(collection: String, recordId: String, isDemo: Boolean)

    @Query("DELETE FROM workspace_records WHERE collection = :collection AND isDemo = :isDemo")
    suspend fun clearCollection(collection: String, isDemo: Boolean)

    @Query("DELETE FROM workspace_records WHERE isDemo = :isDemo")
    suspend fun clearWorkspace(isDemo: Boolean)
}

@Database(
    entities = [WorkspaceRecordEntity::class],
    version = 1,
    exportSchema = false
)
abstract class CasheroDatabase : RoomDatabase() {
    abstract fun workspaceDao(): WorkspaceDao

    companion object {
        @Volatile
        private var INSTANCE: CasheroDatabase? = null

        fun getInstance(context: Context): CasheroDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CasheroDatabase::class.java,
                    "cashero_local.db"
                ).fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

object RecordCollections {
    const val EXPENSES = "expenses"
    const val PAYOUTS = "payouts"
    const val GOALS = "goals"
    const val DEBTS = "debts"
    const val RECURRING = "recurring"
    const val CLIENTS = "clients"
    const val INCOME_STREAMS = "income_streams"
    const val PROJECTS = "projects"
    const val INVOICES = "invoices"
    const val INCOME_RECORDS = "income_records"
    const val FUND_TRANSACTIONS = "fund_transactions"
    const val ASSISTANT_MESSAGES = "assistant_messages"
    const val NOTIFICATIONS = "notifications"
}
