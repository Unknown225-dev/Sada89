package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FolderDao {
    @Query("SELECT * FROM folders ORDER BY name COLLATE NOCASE ASC")
    fun observeFolders(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAllFolders(): List<FolderEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFolder(folder: FolderEntity): Long

    @Query("UPDATE folders SET name = :newName WHERE id = :id")
    suspend fun renameFolder(id: Long, newName: String)

    @Query("DELETE FROM folders WHERE id = :id")
    suspend fun deleteFolder(id: Long)
}

@Dao
interface RecordingDao {
    @Query("SELECT * FROM recordings WHERE isTrashed = 0 ORDER BY createdAt DESC")
    fun observeActiveRecordings(): Flow<List<RecordingEntity>>

    @Query("SELECT * FROM recordings WHERE isTrashed = 1 ORDER BY trashedAt DESC")
    fun observeTrashedRecordings(): Flow<List<RecordingEntity>>

    @Query("SELECT COUNT(*) FROM recordings WHERE isTrashed = 1")
    fun observeTrashedCount(): Flow<Int>

    @Query("SELECT COALESCE(SUM(fileSizeBytes), 0) FROM recordings")
    fun observeTotalUsedBytes(): Flow<Long>

    @Query("SELECT * FROM recordings WHERE isTrashed = 0 ORDER BY createdAt DESC")
    suspend fun getAllActiveRecordings(): List<RecordingEntity>

    @Query("SELECT * FROM recordings WHERE isTrashed = 1")
    suspend fun getAllTrashedRecordings(): List<RecordingEntity>

    @Query("SELECT * FROM recordings WHERE id = :id LIMIT 1")
    suspend fun getRecordingById(id: Long): RecordingEntity?

    @Query("SELECT * FROM recordings WHERE id IN (:ids)")
    suspend fun getRecordingsByIds(ids: List<Long>): List<RecordingEntity>

    @Query("SELECT * FROM recordings WHERE isTrashed = 1 AND trashedAt IS NOT NULL AND trashedAt < :cutoffMs")
    suspend fun getExpiredTrashedRecordings(cutoffMs: Long): List<RecordingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecording(recording: RecordingEntity): Long

    @Update
    suspend fun updateRecording(recording: RecordingEntity)

    @Query("UPDATE recordings SET title = :title WHERE id = :id")
    suspend fun renameRecording(id: Long, title: String)

    @Query("UPDATE recordings SET folderId = :folderId WHERE id = :id")
    suspend fun moveToFolder(id: Long, folderId: Long?)

    @Query("UPDATE recordings SET isTrashed = 1, trashedAt = :now WHERE id = :id")
    suspend fun moveToTrash(id: Long, now: Long)

    @Query("UPDATE recordings SET isTrashed = 1, trashedAt = :now WHERE id IN (:ids)")
    suspend fun moveManyToTrash(ids: List<Long>, now: Long)

    @Query("UPDATE recordings SET isTrashed = 0, trashedAt = NULL WHERE id = :id")
    suspend fun restoreFromTrash(id: Long)

    @Query("DELETE FROM recordings WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM recordings WHERE isTrashed = 1")
    suspend fun deleteAllTrashed()
}
