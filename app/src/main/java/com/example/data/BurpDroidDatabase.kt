package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ProjectEntity::class,
        HttpHistoryEntity::class,
        ScopeRuleEntity::class,
        MatchReplaceRuleEntity::class,
        FindingEntity::class,
        SessionPresetEntity::class,
        CookieEntryEntity::class,
        AuditLogEntity::class,
        NoteEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class BurpDroidDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun historyDao(): HttpHistoryDao
    abstract fun scopeRuleDao(): ScopeRuleDao
    abstract fun matchReplaceDao(): MatchReplaceRuleDao
    abstract fun findingDao(): FindingDao
    abstract fun sessionPresetDao(): SessionPresetDao
    abstract fun cookieEntryDao(): CookieEntryDao
    abstract fun auditLogDao(): AuditLogDao
    abstract fun noteDao(): NoteDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE http_history ADD COLUMN resourceCategory TEXT NOT NULL DEFAULT 'OTHER'")
                db.execSQL("ALTER TABLE http_history ADD COLUMN mimeType TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE http_history ADD COLUMN sourceApp TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE findings ADD COLUMN confidence TEXT NOT NULL DEFAULT 'MEDIUM'")
                db.execSQL("ALTER TABLE findings ADD COLUMN owaspCategory TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE findings ADD COLUMN cweId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE findings ADD COLUMN explanation TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE findings ADD COLUMN reproductionSteps TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS notes (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        projectId INTEGER NOT NULL,
                        historyId INTEGER,
                        title TEXT NOT NULL,
                        contentMarkdown TEXT NOT NULL,
                        tags TEXT NOT NULL,
                        attachmentUri TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_history_project_time ON http_history(projectId, timestamp)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_history_host ON http_history(host)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_findings_project_sev ON findings(projectId, severity)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_notes_project_time ON notes(projectId, updatedAt)")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE http_history ADD COLUMN captureClass TEXT NOT NULL DEFAULT 'UNKNOWN'")
                db.execSQL("ALTER TABLE http_history ADD COLUMN captureReason TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE http_history ADD COLUMN starred INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_history_project_class ON http_history(projectId, captureClass)")
            }
        }

        @Volatile
        private var instance: BurpDroidDatabase? = null

        fun getInstance(context: Context): BurpDroidDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    BurpDroidDatabase::class.java,
                    "burpdroid.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
