package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.SadaApp
import com.example.data.local.FolderEntity
import com.example.data.local.RecordingEntity
import com.example.data.model.AudioChannelMode
import com.example.data.model.AudioFormat
import com.example.data.model.AudioMarker
import com.example.data.model.LanguageMode
import com.example.data.model.LiveRecordingState
import com.example.data.model.NamingPattern
import com.example.data.model.PlaybackState
import com.example.data.model.RecordingPhase
import com.example.data.model.RecordingSettings
import com.example.data.model.SortOrder
import com.example.data.model.StorageInfo
import com.example.data.model.StorageMode
import com.example.data.model.ThemeMode
import com.example.data.storage.StorageManager
import com.example.service.RecordingService
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface SadaEvent {
    data class ShowMessage(val message: String) : SadaEvent
    data class SavedRecording(val title: String) : SadaEvent
    data class BookmarkAdded(val formattedTime: String) : SadaEvent
    data class ShareIntent(val intent: Intent) : SadaEvent
    data class ZipReady(val zipUri: Uri, val count: Int) : SadaEvent
    data class ZipFailed(val reason: String) : SadaEvent
    data object OpusFallbackUsed : SadaEvent
    data object SdCardUnavailableFallback : SadaEvent
}

data class LibraryFilterState(
    val query: String = "",
    val selectedFolderId: Long? = null,
    val showTrash: Boolean = false,
    val sortOrder: SortOrder = SortOrder.NEWEST,
    val selectionMode: Boolean = false,
    val selectedIds: Set<Long> = emptySet()
)

class SadaViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as SadaApp).container
    private val audioEngine = container.audioEngine
    private val audioPlayer = container.audioPlayer
    private val recordingRepo = container.recordingRepository
    private val settingsRepo = container.settingsRepository
    val storageManager = container.storageManager

    val settings: StateFlow<RecordingSettings> = settingsRepo.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = RecordingSettings()
        )

    val liveRecordingState: StateFlow<LiveRecordingState> = audioEngine.state
    val playbackState: StateFlow<PlaybackState> = audioPlayer.state

    val folders: StateFlow<List<FolderEntity>> = recordingRepo.folders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val trashedCount: StateFlow<Int> = recordingRepo.trashedCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val _libraryFilter = MutableStateFlow(LibraryFilterState())
    val libraryFilter: StateFlow<LibraryFilterState> = _libraryFilter.asStateFlow()

    private val _storageRefreshTick = MutableStateFlow(0)

    val storageInfo: StateFlow<StorageInfo> = combine(
        settings,
        recordingRepo.totalUsedBytes,
        _storageRefreshTick
    ) { currentSettings, usedBytes, _ ->
        storageManager.computeStorageInfo(currentSettings, usedBytes)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = StorageInfo()
    )

    val visibleRecordings: StateFlow<List<RecordingEntity>> = combine(
        recordingRepo.activeRecordings,
        recordingRepo.trashedRecordings,
        folders,
        _libraryFilter
    ) { active, trashed, folderList, filter ->
        val base = if (filter.showTrash) trashed else active
        val folderNameById = folderList.associate { it.id to it.name }

        val folderFiltered = if (!filter.showTrash && filter.selectedFolderId != null) {
            base.filter { it.folderId == filter.selectedFolderId }
        } else {
            base
        }

        val queryFiltered = if (filter.query.isBlank()) {
            folderFiltered
        } else {
            val q = filter.query.trim().lowercase()
            folderFiltered.filter { rec ->
                rec.title.lowercase().contains(q) ||
                    rec.fileName.lowercase().contains(q) ||
                    rec.formatName.lowercase().contains(q) ||
                    (rec.folderId?.let { folderNameById[it]?.lowercase()?.contains(q) } == true)
            }
        }

        when (filter.sortOrder) {
            SortOrder.NEWEST -> queryFiltered.sortedByDescending {
                if (filter.showTrash) it.trashedAt ?: it.createdAt else it.createdAt
            }
            SortOrder.OLDEST -> queryFiltered.sortedBy { it.createdAt }
            SortOrder.LONGEST -> queryFiltered.sortedByDescending { it.durationMs }
            SortOrder.LARGEST -> queryFiltered.sortedByDescending { it.fileSizeBytes }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _events = MutableSharedFlow<SadaEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<SadaEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            recordingRepo.purgeExpiredTrash()
        }
    }

    fun refreshStorageInfo() {
        _storageRefreshTick.update { it + 1 }
    }

    // ---- Recording Actions ----

    fun selectRecordingFolder(folderId: Long?) {
        audioEngine.selectTargetFolder(folderId)
    }

    fun startRecording() {
        val currentPhase = liveRecordingState.value.phase
        if (currentPhase is RecordingPhase.Recording || currentPhase is RecordingPhase.Paused) return

        // Stop any active playback cleanly before opening mic
        audioPlayer.stop()

        viewModelScope.launch {
            val result = audioEngine.startRecording(liveRecordingState.value.selectedFolderId)
            if (result.isSuccess) {
                RecordingService.startService(getApplication())
                if (liveRecordingState.value.usedOpusFallback) {
                    _events.tryEmit(SadaEvent.OpusFallbackUsed)
                }
            } else {
                _events.tryEmit(
                    SadaEvent.ShowMessage(result.exceptionOrNull()?.message ?: "Recording failed")
                )
            }
        }
    }

    fun pauseRecording() {
        audioEngine.pauseRecording()
    }

    fun resumeRecording() {
        audioEngine.resumeRecording()
    }

    fun addBookmark(labelPrefix: String = "Marker"): AudioMarker? {
        return audioEngine.addBookmark(labelPrefix)
    }

    fun stopAndSaveRecording() {
        viewModelScope.launch {
            val result = audioEngine.stopAndSave()
            RecordingService.detachService(getApplication())
            result.onSuccess { saved ->
                refreshStorageInfo()
                _events.tryEmit(SadaEvent.SavedRecording(saved.title))
            }.onFailure { err ->
                _events.tryEmit(SadaEvent.ShowMessage(err.message ?: "Save failed"))
            }
        }
    }

    fun discardRecording() {
        audioEngine.discardRecording()
        RecordingService.detachService(getApplication())
    }

    fun clearRecordingError() {
        audioEngine.clearError()
    }

    // ---- Playback Actions ----

    fun togglePlay(recording: RecordingEntity) {
        audioPlayer.togglePlay(recording)
    }

    fun seekTo(recording: RecordingEntity, positionMs: Long) {
        audioPlayer.seekTo(recording, positionMs)
    }

    fun stopPlayback() {
        audioPlayer.stop()
    }

    // ---- Library Filter & Organization ----

    fun updateSearchQuery(query: String) {
        _libraryFilter.update { it.copy(query = query) }
    }

    fun selectLibraryFolder(folderId: Long?) {
        _libraryFilter.update { it.copy(selectedFolderId = folderId, showTrash = false) }
    }

    fun setShowTrash(showTrash: Boolean) {
        _libraryFilter.update {
            it.copy(
                showTrash = showTrash,
                selectedFolderId = if (showTrash) null else it.selectedFolderId,
                selectionMode = false,
                selectedIds = emptySet()
            )
        }
    }

    fun setSortOrder(order: SortOrder) {
        _libraryFilter.update { it.copy(sortOrder = order) }
    }

    fun toggleSelectionMode(enabled: Boolean) {
        _libraryFilter.update {
            it.copy(selectionMode = enabled, selectedIds = if (enabled) it.selectedIds else emptySet())
        }
    }

    fun toggleSelectRecording(id: Long) {
        _libraryFilter.update { state ->
            val updated = if (id in state.selectedIds) {
                state.selectedIds - id
            } else {
                state.selectedIds + id
            }
            state.copy(
                selectionMode = updated.isNotEmpty(),
                selectedIds = updated
            )
        }
    }

    fun createFolder(name: String) {
        viewModelScope.launch {
            recordingRepo.createFolder(name)
        }
    }

    fun deleteFolder(id: Long) {
        viewModelScope.launch {
            if (_libraryFilter.value.selectedFolderId == id) {
                _libraryFilter.update { it.copy(selectedFolderId = null) }
            }
            if (liveRecordingState.value.selectedFolderId == id) {
                audioEngine.selectTargetFolder(null)
            }
            recordingRepo.deleteFolder(id)
        }
    }

    fun renameRecording(id: Long, newTitle: String) {
        viewModelScope.launch {
            recordingRepo.renameRecording(id, newTitle)
        }
    }

    fun moveRecordingToFolder(id: Long, folderId: Long?) {
        viewModelScope.launch {
            recordingRepo.moveToFolder(id, folderId)
        }
    }

    fun moveRecordingToTrash(id: Long) {
        audioPlayer.stopIfPlaying(id)
        viewModelScope.launch {
            recordingRepo.moveToTrash(id)
        }
    }

    fun moveSelectedToTrash() {
        val ids = _libraryFilter.value.selectedIds.toList()
        if (ids.isEmpty()) return
        ids.forEach { audioPlayer.stopIfPlaying(it) }
        _libraryFilter.update { it.copy(selectionMode = false, selectedIds = emptySet()) }
        viewModelScope.launch {
            recordingRepo.moveManyToTrash(ids)
        }
    }

    fun restoreFromTrash(id: Long) {
        viewModelScope.launch {
            recordingRepo.restoreFromTrash(id)
        }
    }

    fun deletePermanently(recording: RecordingEntity) {
        audioPlayer.stopIfPlaying(recording.id)
        viewModelScope.launch {
            recordingRepo.deletePermanently(recording)
            refreshStorageInfo()
        }
    }

    fun emptyTrash() {
        audioPlayer.stop()
        viewModelScope.launch {
            recordingRepo.emptyTrash()
            refreshStorageInfo()
        }
    }

    fun shareRecording(recording: RecordingEntity) {
        val intent = storageManager.buildShareIntent(recording)
        if (intent != null) {
            _events.tryEmit(SadaEvent.ShareIntent(intent))
        } else {
            _events.tryEmit(SadaEvent.ShowMessage("Audio file unavailable"))
        }
    }

    fun exportSelectedAsZip() {
        val ids = _libraryFilter.value.selectedIds.toList()
        viewModelScope.launch {
            val recordings = if (ids.isNotEmpty()) {
                recordingRepo.getRecordingsByIds(ids)
            } else {
                recordingRepo.getAllActiveRecordings()
            }
            if (recordings.isEmpty()) {
                _events.tryEmit(SadaEvent.ZipFailed("EMPTY"))
                return@launch
            }
            val result = storageManager.exportAsZip(recordings)
            result.onSuccess { uri ->
                _libraryFilter.update { it.copy(selectionMode = false, selectedIds = emptySet()) }
                _events.tryEmit(SadaEvent.ZipReady(uri, recordings.size))
            }.onFailure { err ->
                _events.tryEmit(SadaEvent.ZipFailed(err.message ?: "Unknown error"))
            }
        }
    }

    fun exportAllAsZip() {
        viewModelScope.launch {
            val recordings = recordingRepo.getAllActiveRecordings()
            if (recordings.isEmpty()) {
                _events.tryEmit(SadaEvent.ZipFailed("EMPTY"))
                return@launch
            }
            val result = storageManager.exportAsZip(recordings)
            result.onSuccess { uri ->
                _events.tryEmit(SadaEvent.ZipReady(uri, recordings.size))
            }.onFailure { err ->
                _events.tryEmit(SadaEvent.ZipFailed(err.message ?: "Unknown error"))
            }
        }
    }

    // ---- Settings ----

    fun setFormat(format: AudioFormat) {
        viewModelScope.launch {
            settingsRepo.setFormat(format)
            if (format == AudioFormat.OPUS && !StorageManager.IS_OPUS_SUPPORTED) {
                _events.tryEmit(SadaEvent.OpusFallbackUsed)
            }
        }
    }

    fun setSampleRate(rate: Int) {
        viewModelScope.launch { settingsRepo.setSampleRate(rate) }
    }

    fun setBitrate(bitrate: Int) {
        viewModelScope.launch { settingsRepo.setBitrate(bitrate) }
    }

    fun setChannelMode(mode: AudioChannelMode) {
        viewModelScope.launch { settingsRepo.setChannelMode(mode) }
    }

    fun setStorageMode(mode: StorageMode) {
        viewModelScope.launch {
            settingsRepo.setStorageMode(mode)
            if (mode == StorageMode.SD_EXTERNAL && !storageManager.isRemovableSdAvailable()) {
                _events.tryEmit(SadaEvent.SdCardUnavailableFallback)
            }
            refreshStorageInfo()
        }
    }

    fun onSafFolderPicked(treeUri: Uri) {
        try {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            getApplication<Application>().contentResolver.takePersistableUriPermission(treeUri, flags)
        } catch (_: Exception) {
        }
        val displayName = storageManager.resolveFolderDisplayName(treeUri)
        viewModelScope.launch {
            settingsRepo.setSafFolder(treeUri.toString(), displayName)
            refreshStorageInfo()
        }
    }

    fun setNamingPattern(pattern: NamingPattern) {
        viewModelScope.launch { settingsRepo.setNamingPattern(pattern) }
    }

    fun setNamingPrefix(prefix: String) {
        viewModelScope.launch { settingsRepo.setNamingPrefix(prefix) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepo.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setDynamicColor(enabled) }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setHapticsEnabled(enabled) }
    }

    fun setLanguageMode(mode: LanguageMode) {
        viewModelScope.launch { settingsRepo.setLanguageMode(mode) }
    }

    fun previewFileName(settings: RecordingSettings): String {
        val base = storageManager.buildBaseName(
            pattern = settings.namingPattern,
            prefix = settings.namingPrefix,
            sequenceNumber = settings.nextSequenceNumber
        )
        return "$base.${settings.format.extension}"
    }

    override fun onCleared() {
        audioPlayer.stop()
        super.onCleared()
    }
}
