package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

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
    version = 1,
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
        @Volatile
        private var instance: BurpDroidDatabase? = null

        fun getInstance(context: Context): BurpDroidDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    BurpDroidDatabase::class.java,
                    "burpdroid.db"
                ).fallbackToDestructiveMigration(dropAllTables = true).build().also { instance = it }
            }
        }
    }
}
