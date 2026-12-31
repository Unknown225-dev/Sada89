package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoCall
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoCall
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.RecordingPhase
import com.example.reaction.ReactionStage
import com.example.reaction.ReactionViewModel
import com.example.ui.SadaEvent
import com.example.ui.SadaViewModel
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.ReactionScreen
import com.example.ui.screens.RecordScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.SadaAppTheme
import com.example.ui.theme.SadaTheme
import com.example.util.FormatUtils
import kotlinx.coroutines.launch

enum class SadaTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    RECORD(
        route = "route_record",
        labelRes = R.string.nav_record,
        selectedIcon = Icons.Rounded.Mic,
        unselectedIcon = Icons.Outlined.Mic,
        testTag = "nav_tab_record"
    ),
    REACTION(
        route = "route_reaction",
        labelRes = R.string.nav_reaction,
        selectedIcon = Icons.Rounded.VideoCall,
        unselectedIcon = Icons.Outlined.VideoCall,
        testTag = "nav_tab_reaction"
    ),
    LIBRARY(
        route = "route_library",
        labelRes = R.string.nav_library,
        selectedIcon = Icons.Rounded.Folder,
        unselectedIcon = Icons.Outlined.Folder,
        testTag = "nav_tab_library"
    ),
    SETTINGS(
        route = "route_settings",
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_tab_settings"
    )
}

class MainActivity : ComponentActivity() {
    private val viewModel: SadaViewModel by viewModels()
    private val reactionViewModel: ReactionViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            SadaAppTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.dynamicColor,
                languageMode = settings.languageMode
            ) {
                val isDark = SadaTheme.extendedColors.isDark
                SideEffect {
                    enableEdgeToEdge(
                        statusBarStyle = if (isDark) {
                            SystemBarStyle.dark(Color.Transparent.toArgb())
                        } else {
                            SystemBarStyle.light(Color.Transparent.toArgb(), Color.Transparent.toArgb())
                        },
                        navigationBarStyle = if (isDark) {
                            SystemBarStyle.dark(Color.Transparent.toArgb())
                        } else {
                            SystemBarStyle.light(Color.Transparent.toArgb(), Color.Transparent.toArgb())
                        }
                    )
                }

                SadaRootApp(
                    viewModel = viewModel,
                    reactionViewModel = reactionViewModel,
                    onLaunchIntent = { intent ->
                        try {
                            startActivity(Intent.createChooser(intent, null))
                        } catch (_: Exception) {
                        }
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshStorageInfo()
    }
}

@Composable
private fun SadaRootApp(
    viewModel: SadaViewModel,
    reactionViewModel: ReactionViewModel,
    onLaunchIntent: (Intent) -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val liveState by viewModel.liveRecordingState.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val recordings by viewModel.visibleRecordings.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val trashedCount by viewModel.trashedCount.collectAsStateWithLifecycle()
    val libraryFilter by viewModel.libraryFilter.collectAsStateWithLifecycle()
    val storageInfo by viewModel.storageInfo.collectAsStateWithLifecycle()
    val reactionState by reactionViewModel.state.collectAsStateWithLifecycle()

    val localizedContext = SadaTheme.localeInfo.localizedContext
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var currentTab by rememberSaveable { mutableStateOf(SadaTab.RECORD) }
    val isRecordingActive = liveState.phase is RecordingPhase.Recording ||
        liveState.phase is RecordingPhase.Paused

    // One-shot ViewModel events
    LaunchedEffect(viewModel, localizedContext) {
        viewModel.events.collect { event ->
            when (event) {
                is SadaEvent.ShowMessage -> {
                    snackbarHostState.showSnackbar(event.message)
                }
                is SadaEvent.SavedRecording -> {
                    snackbarHostState.showSnackbar(
                        localizedContext.getString(R.string.record_saved_toast, event.title)
                    )
                }
                is SadaEvent.BookmarkAdded -> {
                    snackbarHostState.showSnackbar(
                        localizedContext.getString(R.string.record_bookmark_added, event.formattedTime)
                    )
                }
                is SadaEvent.ShareIntent -> {
                    onLaunchIntent(event.intent)
                }
                is SadaEvent.ZipReady -> {
                    snackbarHostState.showSnackbar(
                        localizedContext.getString(R.string.library_export_zip_success, event.count)
                    )
                    onLaunchIntent(viewModel.storageManager.buildZipShareIntent(event.zipUri))
                }
                is SadaEvent.ZipFailed -> {
                    val msg = if (event.reason == "EMPTY") {
                        localizedContext.getString(R.string.library_export_zip_empty)
                    } else {
                        localizedContext.getString(R.string.library_export_zip_failed, event.reason)
                    }
                    snackbarHostState.showSnackbar(msg)
                }
                is SadaEvent.OpusFallbackUsed -> {
                    snackbarHostState.showSnackbar(
                        localizedContext.getString(R.string.record_opus_fallback_note)
                    )
                }
                is SadaEvent.SdCardUnavailableFallback -> {
                    snackbarHostState.showSnackbar(
                        localizedContext.getString(R.string.settings_storage_sd_unavailable)
                    )
                }
            }
        }
    }

    // Back navigation for secondary tabs & sub-modes
    BackHandler(
        enabled = currentTab != SadaTab.RECORD || libraryFilter.selectionMode || libraryFilter.showTrash
    ) {
        when {
            currentTab == SadaTab.LIBRARY && libraryFilter.selectionMode -> {
                viewModel.toggleSelectionMode(false)
            }
            currentTab == SadaTab.LIBRARY && libraryFilter.showTrash -> {
                viewModel.setShowTrash(false)
            }
            currentTab != SadaTab.RECORD -> {
                currentTab = SadaTab.RECORD
            }
        }
    }

    val previewFileName = remember(
        settings.namingPattern,
        settings.namingPrefix,
        settings.nextSequenceNumber,
        settings.format
    ) {
        viewModel.previewFileName(settings)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp
        val isFullScreenStudio = currentTab == SadaTab.REACTION &&
            (reactionState.stage == ReactionStage.STUDIO || reactionState.stage == ReactionStage.MERGING)

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail && !isFullScreenStudio) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        SadaTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (tab == SadaTab.REACTION) viewModel.stopPlayback()
                                    currentTab = tab
                                },
                                icon = {
                                    SadaNavIcon(
                                        tab = tab,
                                        selected = selected,
                                        isRecordingActive = isRecordingActive
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail && !isFullScreenStudio) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.weight(1f))
                        SadaTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    if (tab == SadaTab.REACTION) viewModel.stopPlayback()
                                    currentTab = tab
                                },
                                icon = {
                                    SadaNavIcon(
                                        tab = tab,
                                        selected = selected,
                                        isRecordingActive = isRecordingActive
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    AnimatedContent(
                        targetState = currentTab,
                        transitionSpec = {
                            val dir = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                            (fadeIn() + slideInHorizontally { it / 16 * dir }) togetherWith
                                (fadeOut() + slideOutHorizontally { -it / 16 * dir })
                        },
                        label = "tab_transition"
                    ) { tab ->
                        when (tab) {
                            SadaTab.RECORD -> RecordScreen(
                                liveState = liveState,
                                settings = settings,
                                storageInfo = storageInfo,
                                folders = folders,
                                onStartRecording = viewModel::startRecording,
                                onPauseRecording = viewModel::pauseRecording,
                                onResumeRecording = viewModel::resumeRecording,
                                onStopAndSave = viewModel::stopAndSaveRecording,
                                onDiscard = viewModel::discardRecording,
                                onAddBookmark = { prefix ->
                                    val marker = viewModel.addBookmark(prefix)
                                    if (marker != null) {
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                localizedContext.getString(
                                                    R.string.record_bookmark_added,
                                                    FormatUtils.formatDurationShort(marker.timestampMs)
                                                )
                                            )
                                        }
                                    }
                                },
                                onSelectFolder = viewModel::selectRecordingFolder,
                                onClearError = viewModel::clearRecordingError
                            )

                            SadaTab.REACTION -> ReactionScreen(
                                viewModel = reactionViewModel,
                                onShowMessage = { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                },
                                onLaunchShareIntent = onLaunchIntent
                            )

                            SadaTab.LIBRARY -> LibraryScreen(
                                recordings = recordings,
                                folders = folders,
                                trashedCount = trashedCount,
                                filter = libraryFilter,
                                playbackState = playbackState,
                                onSearchChange = viewModel::updateSearchQuery,
                                onSelectFolder = viewModel::selectLibraryFolder,
                                onSetShowTrash = viewModel::setShowTrash,
                                onSetSortOrder = viewModel::setSortOrder,
                                onToggleSelect = viewModel::toggleSelectRecording,
                                onClearSelection = { viewModel.toggleSelectionMode(false) },
                                onTogglePlay = viewModel::togglePlay,
                                onSeekTo = viewModel::seekTo,
                                onCreateFolder = viewModel::createFolder,
                                onRenameRecording = viewModel::renameRecording,
                                onMoveToFolder = viewModel::moveRecordingToFolder,
                                onMoveToTrash = { rec ->
                                    viewModel.moveRecordingToTrash(rec.id)
                                    scope.launch {
                                        val res = snackbarHostState.showSnackbar(
                                            message = localizedContext.getString(R.string.library_moved_to_trash),
                                            actionLabel = localizedContext.getString(R.string.library_undo),
                                            duration = SnackbarDuration.Short
                                        )
                                        if (res == SnackbarResult.ActionPerformed) {
                                            viewModel.restoreFromTrash(rec.id)
                                        }
                                    }
                                },
                                onTrashSelected = viewModel::moveSelectedToTrash,
                                onRestoreFromTrash = { rec -> viewModel.restoreFromTrash(rec.id) },
                                onDeletePermanently = viewModel::deletePermanently,
                                onEmptyTrash = viewModel::emptyTrash,
                                onShare = viewModel::shareRecording,
                                onExportZip = viewModel::exportSelectedAsZip
                            )

                            SadaTab.SETTINGS -> SettingsScreen(
                                settings = settings,
                                storageInfo = storageInfo,
                                previewFileName = previewFileName,
                                onSetFormat = viewModel::setFormat,
                                onSetSampleRate = viewModel::setSampleRate,
                                onSetBitrate = viewModel::setBitrate,
                                onSetChannelMode = viewModel::setChannelMode,
                                onSetStorageMode = viewModel::setStorageMode,
                                onSafFolderPicked = viewModel::onSafFolderPicked,
                                onSetNamingPattern = viewModel::setNamingPattern,
                                onSetNamingPrefix = viewModel::setNamingPrefix,
                                onSetThemeMode = viewModel::setThemeMode,
                                onSetDynamicColor = viewModel::setDynamicColor,
                                onSetHapticsEnabled = viewModel::setHapticsEnabled,
                                onSetLanguageMode = viewModel::setLanguageMode,
                                onExportAllZip = viewModel::exportAllAsZip
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SadaNavIcon(
    tab: SadaTab,
    selected: Boolean,
    isRecordingActive: Boolean
) {
    val icon = if (selected) tab.selectedIcon else tab.unselectedIcon
    if (tab == SadaTab.RECORD && isRecordingActive && !selected) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = SadaTheme.extendedColors.recordActive,
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                )
            }
        ) {
            Icon(imageVector = icon, contentDescription = null)
        }
    } else {
        Icon(imageVector = icon, contentDescription = null)
    }
}
