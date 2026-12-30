package com.example

import android.app.Application
import com.example.audio.SadaAudioEngine
import com.example.audio.SadaAudioPlayer
import com.example.data.local.SadaDatabase
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.RecordingRepository
import com.example.data.storage.StorageManager

class AppContainer(application: Application) {
    val database: SadaDatabase = SadaDatabase.getInstance(application)
    val settingsRepository: SettingsRepository = SettingsRepository(application)
    val storageManager: StorageManager = StorageManager(application)
    val recordingRepository: RecordingRepository = RecordingRepository(
        recordingDao = database.recordingDao(),
        folderDao = database.folderDao(),
        storageManager = storageManager
    )
    val audioEngine: SadaAudioEngine = SadaAudioEngine(
        context = application,
        settingsRepository = settingsRepository,
        storageManager = storageManager,
        recordingRepository = recordingRepository
    )
    val audioPlayer: SadaAudioPlayer = SadaAudioPlayer(
        context = application,
        storageManager = storageManager
    )
}

class SadaApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
