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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

const val GUEST_USER_ID = "local_guest"

@Entity(
    tableName = "workspace_records",
    primaryKeys = ["userId", "collection", "recordId", "isDemo"]
)
data class WorkspaceRecordEntity(
    val userId: String = GUEST_USER_ID,
    val collection: String,
    val recordId: String,
    val isDemo: Boolean,
    val payloadJson: String,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Dao
interface WorkspaceDao {
    @Query("SELECT * FROM workspace_records WHERE userId = :userId AND isDemo = :isDemo AND collection NOT IN ('${RecordCollections.PENDING_SYNC_OPS}', '${RecordCollections.STATEMENT_IMPORT_JOBS}') ORDER BY updatedAt DESC")
    fun observeRecords(userId: String, isDemo: Boolean): Flow<List<WorkspaceRecordEntity>>

    @Query("SELECT * FROM workspace_records WHERE userId = :userId AND collection = :collection AND isDemo = :isDemo ORDER BY updatedAt DESC")
    fun observeCollection(userId: String, collection: String, isDemo: Boolean): Flow<List<WorkspaceRecordEntity>>

    @Query("SELECT * FROM workspace_records WHERE userId = :userId AND collection = :collection AND isDemo = :isDemo")
    suspend fun getRecordsByCollection(userId: String, collection: String, isDemo: Boolean): List<WorkspaceRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecord(record: WorkspaceRecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(records: List<WorkspaceRecordEntity>)

    @Query("DELETE FROM workspace_records WHERE userId = :userId AND collection = :collection AND recordId = :recordId AND isDemo = :isDemo")
    suspend fun deleteRecord(userId: String, collection: String, recordId: String, isDemo: Boolean)

    @Query("DELETE FROM workspace_records WHERE userId = :userId AND collection = :collection AND isDemo = :isDemo")
    suspend fun clearCollection(userId: String, collection: String, isDemo: Boolean)

    @Query("DELETE FROM workspace_records WHERE userId = :userId AND isDemo = :isDemo")
    suspend fun clearWorkspace(userId: String, isDemo: Boolean)

    @Query("DELETE FROM workspace_records WHERE userId = :userId")
    suspend fun clearAllForUser(userId: String)
}

@Database(
    entities = [WorkspaceRecordEntity::class],
    version = 2,
    exportSchema = false
)
abstract class CasheroDatabase : RoomDatabase() {
    abstract fun workspaceDao(): WorkspaceDao

    companion object {
        @Volatile
        private var INSTANCE: CasheroDatabase? = null

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS workspace_records_new (
                        userId TEXT NOT NULL,
                        collection TEXT NOT NULL,
                        recordId TEXT NOT NULL,
                        isDemo INTEGER NOT NULL,
                        payloadJson TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        PRIMARY KEY(userId, collection, recordId, isDemo)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO workspace_records_new (userId, collection, recordId, isDemo, payloadJson, updatedAt)
                    SELECT '$GUEST_USER_ID', collection, recordId, isDemo, payloadJson, updatedAt
                    FROM workspace_records
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE workspace_records")
                db.execSQL("ALTER TABLE workspace_records_new RENAME TO workspace_records")
            }
        }

        fun getInstance(context: Context): CasheroDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CasheroDatabase::class.java,
                    "cashero_local.db"
                ).addMigrations(MIGRATION_1_2)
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
    const val PENDING_SYNC_OPS = "pending_sync_ops"
    const val STATEMENT_IMPORT_JOBS = "statement_import_jobs"
}
