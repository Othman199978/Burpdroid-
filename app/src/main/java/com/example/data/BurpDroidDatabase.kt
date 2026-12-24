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
        AuditLogEntity::class
    ],
    version = 2,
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

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE http_history ADD COLUMN resourceCategory TEXT NOT NULL DEFAULT 'OTHER'")
                db.execSQL("ALTER TABLE http_history ADD COLUMN mimeType TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE http_history ADD COLUMN sourceApp TEXT NOT NULL DEFAULT ''")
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
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
