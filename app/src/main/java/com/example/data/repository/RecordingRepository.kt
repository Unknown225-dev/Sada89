package com.example.data.repository

import com.example.data.local.FolderDao
import com.example.data.local.FolderEntity
import com.example.data.local.RecordingDao
import com.example.data.local.RecordingEntity
import com.example.data.storage.StorageManager
import kotlinx.coroutines.flow.Flow

class RecordingRepository(
    private val recordingDao: RecordingDao,
    private val folderDao: FolderDao,
    private val storageManager: StorageManager
) {
    val activeRecordings: Flow<List<RecordingEntity>> = recordingDao.observeActiveRecordings()
    val trashedRecordings: Flow<List<RecordingEntity>> = recordingDao.observeTrashedRecordings()
    val trashedCount: Flow<Int> = recordingDao.observeTrashedCount()
    val totalUsedBytes: Flow<Long> = recordingDao.observeTotalUsedBytes()
    val folders: Flow<List<FolderEntity>> = folderDao.observeFolders()

    suspend fun insertRecording(recording: RecordingEntity): Long =
        recordingDao.insertRecording(recording)

    suspend fun renameRecording(id: Long, newTitle: String) {
        val cleaned = newTitle.trim()
        if (cleaned.isNotEmpty()) {
            recordingDao.renameRecording(id, cleaned)
        }
    }

    suspend fun moveToFolder(id: Long, folderId: Long?) {
        recordingDao.moveToFolder(id, folderId)
    }

    suspend fun moveToTrash(id: Long) {
        recordingDao.moveToTrash(id, System.currentTimeMillis())
    }

    suspend fun moveManyToTrash(ids: List<Long>) {
        if (ids.isNotEmpty()) {
            recordingDao.moveManyToTrash(ids, System.currentTimeMillis())
        }
    }

    suspend fun restoreFromTrash(id: Long) {
        recordingDao.restoreFromTrash(id)
    }

    suspend fun deletePermanently(recording: RecordingEntity) {
        storageManager.deletePhysicalFile(recording)
        recordingDao.deleteById(recording.id)
    }

    suspend fun emptyTrash() {
        val trashed = recordingDao.getAllTrashedRecordings()
        trashed.forEach { storageManager.deletePhysicalFile(it) }
        recordingDao.deleteAllTrashed()
    }

    suspend fun purgeExpiredTrash() {
        val cutoff = System.currentTimeMillis() - THIRTY_DAYS_MS
        val expired = recordingDao.getExpiredTrashedRecordings(cutoff)
        expired.forEach {
            storageManager.deletePhysicalFile(it)
            recordingDao.deleteById(it.id)
        }
    }

    suspend fun createFolder(name: String): Long {
        val cleaned = name.trim()
        if (cleaned.isEmpty()) return -1L
        return folderDao.insertFolder(FolderEntity(name = cleaned))
    }

    suspend fun deleteFolder(id: Long) {
        folderDao.deleteFolder(id)
    }

    suspend fun getAllActiveRecordings(): List<RecordingEntity> =
        recordingDao.getAllActiveRecordings()

    suspend fun getRecordingsByIds(ids: List<Long>): List<RecordingEntity> =
        if (ids.isEmpty()) emptyList() else recordingDao.getRecordingsByIds(ids)

    companion object {
        private const val THIRTY_DAYS_MS: Long = 30L * 24L * 60L * 60L * 1000L
    }
}
