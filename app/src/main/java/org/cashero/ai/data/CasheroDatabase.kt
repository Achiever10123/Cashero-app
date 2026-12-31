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
import androidx.room.Transaction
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

@Entity(
    tableName = "import_jobs",
    primaryKeys = ["userId", "jobId"]
)
data class ImportJobEntity(
    val userId: String = GUEST_USER_ID,
    val jobId: String,
    val payloadJson: String,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "pending_sync_ops",
    primaryKeys = ["userId", "opKey"]
)
data class PendingSyncOpEntity(
    val userId: String = GUEST_USER_ID,
    val opKey: String,
    val payloadJson: String,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "import_metadata",
    primaryKeys = ["userId", "recordId"]
)
data class ImportMetadataEntity(
    val userId: String = GUEST_USER_ID,
    val recordId: String,
    val payloadJson: String,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Dao
interface ImportJobDao {
    @Query("SELECT * FROM import_jobs WHERE userId = :userId ORDER BY updatedAt DESC")
    fun observeJobs(userId: String): Flow<List<ImportJobEntity>>

    @Query("SELECT * FROM import_jobs WHERE userId = :userId AND jobId = :jobId LIMIT 1")
    suspend fun getJob(userId: String, jobId: String): ImportJobEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertJob(job: ImportJobEntity)

    @Query("DELETE FROM import_jobs WHERE userId = :userId AND jobId = :jobId")
    suspend fun deleteJob(userId: String, jobId: String)

    @Query("DELETE FROM import_jobs WHERE userId = :userId")
    suspend fun clearAllForUser(userId: String)
}

@Dao
interface PendingSyncOpDao {
    @Query("SELECT * FROM pending_sync_ops WHERE userId = :userId ORDER BY updatedAt ASC")
    suspend fun getAll(userId: String): List<PendingSyncOpEntity>

    @Query("SELECT COUNT(*) FROM pending_sync_ops WHERE userId = :userId")
    suspend fun count(userId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(op: PendingSyncOpEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(ops: List<PendingSyncOpEntity>)

    @Query("DELETE FROM pending_sync_ops WHERE userId = :userId AND opKey = :opKey")
    suspend fun delete(userId: String, opKey: String)

    @Query("DELETE FROM pending_sync_ops WHERE userId = :userId")
    suspend fun clearForUser(userId: String)
}

@Dao
interface ImportMetadataDao {
    @Query("SELECT * FROM import_metadata WHERE userId = :userId AND recordId LIKE :prefix || '%' ORDER BY updatedAt DESC")
    fun observeByPrefix(userId: String, prefix: String): Flow<List<ImportMetadataEntity>>

    @Query("SELECT * FROM import_metadata WHERE userId = :userId AND recordId = :recordId LIMIT 1")
    fun observeById(userId: String, recordId: String): Flow<ImportMetadataEntity?>

    @Query("SELECT * FROM import_metadata WHERE userId = :userId AND recordId LIKE :prefix || '%' ORDER BY updatedAt DESC")
    suspend fun getByPrefix(userId: String, prefix: String): List<ImportMetadataEntity>

    @Query("SELECT * FROM import_metadata WHERE userId = :userId AND recordId = :recordId LIMIT 1")
    suspend fun getById(userId: String, recordId: String): ImportMetadataEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ImportMetadataEntity)

    @Query("DELETE FROM import_metadata WHERE userId = :userId AND recordId = :recordId")
    suspend fun deleteById(userId: String, recordId: String)

    @Query("DELETE FROM import_metadata WHERE userId = :userId")
    suspend fun clearForUser(userId: String)
}

@Dao
interface WorkspaceDao {
    @Query("SELECT * FROM workspace_records WHERE userId = :userId AND isDemo = :isDemo AND collection NOT IN ('${RecordCollections.PENDING_SYNC_OPS}', '${RecordCollections.STATEMENT_IMPORT_JOBS}') ORDER BY updatedAt DESC")
    fun observeRecords(userId: String, isDemo: Boolean): Flow<List<WorkspaceRecordEntity>>

    @Query("SELECT * FROM workspace_records WHERE userId = :userId AND collection = :collection AND isDemo = :isDemo ORDER BY updatedAt DESC")
    fun observeCollection(userId: String, collection: String, isDemo: Boolean): Flow<List<WorkspaceRecordEntity>>

    @Query("SELECT * FROM workspace_records WHERE userId = :userId AND collection = :collection AND recordId LIKE :prefix || '%' AND isDemo = :isDemo ORDER BY updatedAt DESC")
    fun observeCollectionByPrefix(userId: String, collection: String, prefix: String, isDemo: Boolean): Flow<List<WorkspaceRecordEntity>>

    @Query("SELECT * FROM workspace_records WHERE userId = :userId AND collection = :collection AND recordId = :recordId AND isDemo = :isDemo LIMIT 1")
    fun observeRecordById(userId: String, collection: String, recordId: String, isDemo: Boolean): Flow<WorkspaceRecordEntity?>

    @Query("SELECT * FROM workspace_records WHERE userId = :userId AND collection = :collection AND isDemo = :isDemo")
    suspend fun getRecordsByCollection(userId: String, collection: String, isDemo: Boolean): List<WorkspaceRecordEntity>

    @Query("SELECT * FROM workspace_records WHERE userId = :userId AND collection = :collection AND recordId LIKE :prefix || '%' AND isDemo = :isDemo ORDER BY updatedAt DESC")
    suspend fun getRecordsByCollectionAndPrefix(userId: String, collection: String, prefix: String, isDemo: Boolean): List<WorkspaceRecordEntity>

    @Query("SELECT * FROM workspace_records WHERE userId = :userId AND collection = :collection AND recordId = :recordId AND isDemo = :isDemo LIMIT 1")
    suspend fun getRecordById(userId: String, collection: String, recordId: String, isDemo: Boolean): WorkspaceRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecord(record: WorkspaceRecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(records: List<WorkspaceRecordEntity>)

    @Query("DELETE FROM workspace_records WHERE userId = :userId AND collection = :collection AND recordId = :recordId AND isDemo = :isDemo")
    suspend fun deleteRecord(userId: String, collection: String, recordId: String, isDemo: Boolean)

    @Query("DELETE FROM workspace_records WHERE userId = :userId AND collection = :collection AND recordId LIKE :prefix || '%' AND isDemo = :isDemo")
    suspend fun deleteByCollectionAndPrefix(userId: String, collection: String, prefix: String, isDemo: Boolean)

    @Query("DELETE FROM workspace_records WHERE userId = :userId AND collection = :collection AND isDemo = :isDemo")
    suspend fun clearCollection(userId: String, collection: String, isDemo: Boolean)

    @Query("DELETE FROM workspace_records WHERE userId = :userId AND isDemo = :isDemo")
    suspend fun clearWorkspace(userId: String, isDemo: Boolean)

    @Query("DELETE FROM workspace_records WHERE userId = :userId")
    suspend fun clearAllForUser(userId: String)

    @Transaction
    suspend fun replaceWorkspaceAtomic(
        userId: String,
        isDemo: Boolean,
        records: List<WorkspaceRecordEntity>,
    ) {
        clearWorkspace(userId, isDemo)
        if (records.isNotEmpty()) {
            upsertAll(records)
        }
    }
}

@Database(
    entities = [
        WorkspaceRecordEntity::class,
        ImportJobEntity::class,
        PendingSyncOpEntity::class,
        ImportMetadataEntity::class,
    ],
    version = 4,
    exportSchema = false
)
abstract class CasheroDatabase : RoomDatabase() {
    abstract fun workspaceDao(): WorkspaceDao
    abstract fun importJobDao(): ImportJobDao
    abstract fun pendingSyncOpDao(): PendingSyncOpDao
    abstract fun importMetadataDao(): ImportMetadataDao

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

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS import_jobs (
                        userId TEXT NOT NULL,
                        jobId TEXT NOT NULL,
                        payloadJson TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        PRIMARY KEY(userId, jobId)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO import_jobs (userId, jobId, payloadJson, updatedAt)
                    SELECT userId, substr(recordId, 5), payloadJson, updatedAt
                    FROM workspace_records
                    WHERE collection = '${RecordCollections.STATEMENT_IMPORT_JOBS}'
                      AND recordId LIKE 'job|%'
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    DELETE FROM workspace_records
                    WHERE collection = '${RecordCollections.STATEMENT_IMPORT_JOBS}'
                      AND (recordId LIKE 'job|%' OR recordId LIKE 'chunk|%')
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS pending_sync_ops (
                        userId TEXT NOT NULL,
                        opKey TEXT NOT NULL,
                        payloadJson TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        PRIMARY KEY(userId, opKey)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO pending_sync_ops (userId, opKey, payloadJson, updatedAt)
                    SELECT userId, recordId, payloadJson, updatedAt
                    FROM workspace_records
                    WHERE collection = '${RecordCollections.PENDING_SYNC_OPS}'
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    DELETE FROM workspace_records
                    WHERE collection = '${RecordCollections.PENDING_SYNC_OPS}'
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS import_metadata (
                        userId TEXT NOT NULL,
                        recordId TEXT NOT NULL,
                        payloadJson TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        PRIMARY KEY(userId, recordId)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO import_metadata (userId, recordId, payloadJson, updatedAt)
                    SELECT userId, recordId, payloadJson, updatedAt
                    FROM workspace_records
                    WHERE collection = '${RecordCollections.STATEMENT_IMPORT_JOBS}'
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    DELETE FROM workspace_records
                    WHERE collection = '${RecordCollections.STATEMENT_IMPORT_JOBS}'
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): CasheroDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CasheroDatabase::class.java,
                    "cashero_local.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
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
