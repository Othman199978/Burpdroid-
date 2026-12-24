package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY id ASC")
    fun observeAll(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ProjectEntity?

    @Query("SELECT COUNT(*) FROM projects")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(project: ProjectEntity): Long

    @Query("UPDATE projects SET name = :newName, description = :newDescription WHERE id = :id")
    suspend fun rename(id: Long, newName: String, newDescription: String)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface HttpHistoryDao {
    @Query("SELECT * FROM http_history WHERE projectId = :projectId ORDER BY timestamp DESC")
    fun observeByProject(projectId: Long): Flow<List<HttpHistoryEntity>>

    @Query("SELECT * FROM http_history WHERE projectId = :projectId ORDER BY timestamp DESC")
    suspend fun getAllByProject(projectId: Long): List<HttpHistoryEntity>

    @Query("SELECT * FROM http_history WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): HttpHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: HttpHistoryEntity): Long

    @Query("UPDATE http_history SET starred = :starred, captureClass = :captureClass, captureReason = :captureReason WHERE id = :id")
    suspend fun updateStarredAndClass(id: Long, starred: Boolean, captureClass: String, captureReason: String)

    @Query("DELETE FROM http_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM http_history WHERE projectId = :projectId")
    suspend fun clearProject(projectId: Long)
}

@Dao
interface ScopeRuleDao {
    @Query("SELECT * FROM scope_rules WHERE projectId = :projectId ORDER BY isInclude DESC, id ASC")
    fun observeByProject(projectId: Long): Flow<List<ScopeRuleEntity>>

    @Query("SELECT * FROM scope_rules WHERE projectId = :projectId ORDER BY isInclude DESC, id ASC")
    suspend fun getAllByProject(projectId: Long): List<ScopeRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rule: ScopeRuleEntity): Long

    @Update
    suspend fun update(rule: ScopeRuleEntity)

    @Query("DELETE FROM scope_rules WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM scope_rules WHERE projectId = :projectId")
    suspend fun clearProject(projectId: Long)
}

@Dao
interface MatchReplaceRuleDao {
    @Query("SELECT * FROM match_replace_rules WHERE projectId = :projectId ORDER BY priority ASC, id ASC")
    fun observeByProject(projectId: Long): Flow<List<MatchReplaceRuleEntity>>

    @Query("SELECT * FROM match_replace_rules WHERE projectId = :projectId ORDER BY priority ASC, id ASC")
    suspend fun getAllByProject(projectId: Long): List<MatchReplaceRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rule: MatchReplaceRuleEntity): Long

    @Update
    suspend fun update(rule: MatchReplaceRuleEntity)

    @Query("DELETE FROM match_replace_rules WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM match_replace_rules WHERE projectId = :projectId")
    suspend fun clearProject(projectId: Long)
}

@Dao
interface FindingDao {
    @Query("SELECT * FROM findings WHERE projectId = :projectId ORDER BY timestamp DESC")
    fun observeByProject(projectId: Long): Flow<List<FindingEntity>>

    @Query("SELECT * FROM findings WHERE projectId = :projectId ORDER BY timestamp DESC")
    suspend fun getAllByProject(projectId: Long): List<FindingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(finding: FindingEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(findings: List<FindingEntity>)

    @Query("DELETE FROM findings WHERE historyId = :historyId")
    suspend fun deleteByHistoryId(historyId: Long)

    @Query("DELETE FROM findings WHERE projectId = :projectId")
    suspend fun clearProject(projectId: Long)
}

@Dao
interface SessionPresetDao {
    @Query("SELECT * FROM session_presets WHERE projectId = :projectId ORDER BY updatedAt DESC")
    fun observeByProject(projectId: Long): Flow<List<SessionPresetEntity>>

    @Query("SELECT * FROM session_presets WHERE projectId = :projectId ORDER BY updatedAt DESC")
    suspend fun getAllByProject(projectId: Long): List<SessionPresetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(preset: SessionPresetEntity): Long

    @Query("DELETE FROM session_presets WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM session_presets WHERE projectId = :projectId")
    suspend fun clearProject(projectId: Long)
}

@Dao
interface CookieEntryDao {
    @Query("SELECT * FROM cookie_entries WHERE projectId = :projectId ORDER BY domain ASC, name ASC")
    fun observeByProject(projectId: Long): Flow<List<CookieEntryEntity>>

    @Query("SELECT * FROM cookie_entries WHERE projectId = :projectId ORDER BY domain ASC, name ASC")
    suspend fun getAllByProject(projectId: Long): List<CookieEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(cookie: CookieEntryEntity): Long

    @Query("DELETE FROM cookie_entries WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM cookie_entries WHERE projectId = :projectId")
    suspend fun clearProject(projectId: Long)
}

@Dao
interface AuditLogDao {
    @Query("SELECT * FROM audit_logs WHERE projectId = :projectId ORDER BY timestamp DESC LIMIT 200")
    fun observeByProject(projectId: Long): Flow<List<AuditLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: AuditLogEntity): Long

    @Query("DELETE FROM audit_logs WHERE projectId = :projectId")
    suspend fun clearProject(projectId: Long)
}

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes WHERE projectId = :projectId ORDER BY updatedAt DESC")
    fun observeByProject(projectId: Long): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE projectId = :projectId ORDER BY updatedAt DESC")
    suspend fun getAllByProject(projectId: Long): List<NoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(note: NoteEntity): Long

    @Update
    suspend fun update(note: NoteEntity)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM notes WHERE projectId = :projectId")
    suspend fun clearProject(projectId: Long)
}

@Dao
interface ObservationDao {
    @Query("SELECT * FROM observations WHERE projectId = :projectId ORDER BY timestamp DESC")
    fun observeByProject(projectId: Long): Flow<List<ObservationEntity>>

    @Query("SELECT * FROM observations WHERE projectId = :projectId ORDER BY timestamp DESC")
    suspend fun getAllByProject(projectId: Long): List<ObservationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(observation: ObservationEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(observations: List<ObservationEntity>)

    @Query("DELETE FROM observations WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM observations WHERE projectId = :projectId")
    suspend fun clearProject(projectId: Long)
}
