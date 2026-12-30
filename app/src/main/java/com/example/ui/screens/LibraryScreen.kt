package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.FolderEntity
import com.example.data.local.RecordingEntity
import com.example.data.model.AudioFormat
import com.example.data.model.AudioMarker
import com.example.data.model.PlaybackState
import com.example.data.model.SortOrder
import com.example.ui.LibraryFilterState
import com.example.ui.components.MiniPlaybackWaveform
import com.example.ui.theme.MonoBadgeTextStyle
import com.example.ui.theme.SadaTheme
import com.example.util.FormatUtils

@Composable
fun LibraryScreen(
    recordings: List<RecordingEntity>,
    folders: List<FolderEntity>,
    trashedCount: Int,
    filter: LibraryFilterState,
    playbackState: PlaybackState,
    onSearchChange: (String) -> Unit,
    onSelectFolder: (Long?) -> Unit,
    onSetShowTrash: (Boolean) -> Unit,
    onSetSortOrder: (SortOrder) -> Unit,
    onToggleSelect: (Long) -> Unit,
    onClearSelection: () -> Unit,
    onTogglePlay: (RecordingEntity) -> Unit,
    onSeekTo: (RecordingEntity, Long) -> Unit,
    onCreateFolder: (String) -> Unit,
    onRenameRecording: (Long, String) -> Unit,
    onMoveToFolder: (Long, Long?) -> Unit,
    onMoveToTrash: (RecordingEntity) -> Unit,
    onTrashSelected: () -> Unit,
    onRestoreFromTrash: (RecordingEntity) -> Unit,
    onDeletePermanently: (RecordingEntity) -> Unit,
    onEmptyTrash: () -> Unit,
    onShare: (RecordingEntity) -> Unit,
    onExportZip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val locale = SadaTheme.localeInfo.locale
    var showSortMenu by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showEmptyTrashDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<RecordingEntity?>(null) }
    var moveTarget by remember { mutableStateOf<RecordingEntity?>(null) }
    var permDeleteTarget by remember { mutableStateOf<RecordingEntity?>(null) }

    val folderNameMap = remember(folders) {
        folders.associate { it.id to it.name }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
        ) {
            // Header / Contextual Selection Bar
            if (filter.selectionMode) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onClearSelection) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.library_cancel),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Text(
                            text = stringResource(
                                R.string.library_selected_count,
                                filter.selectedIds.size
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onExportZip,
                            modifier = Modifier.testTag("export_selected_zip_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Archive,
                                contentDescription = stringResource(R.string.library_export_selected),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        IconButton(
                            onClick = onTrashSelected,
                            modifier = Modifier.testTag("trash_selected_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(R.string.library_trash_selected),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(
                            if (filter.showTrash) R.string.library_trash_title else R.string.library_title
                        ),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )

                    if (filter.showTrash) {
                        if (recordings.isNotEmpty()) {
                            TextButton(
                                onClick = { showEmptyTrashDialog = true },
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                                ),
                                modifier = Modifier.testTag("empty_trash_button")
                            ) {
                                Text(stringResource(R.string.library_empty_trash))
                            }
                        }
                    } else {
                        IconButton(
                            onClick = { showNewFolderDialog = true },
                            modifier = Modifier.testTag("new_folder_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CreateNewFolder,
                                contentDescription = stringResource(R.string.library_new_folder),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        IconButton(
                            onClick = onExportZip,
                            modifier = Modifier.testTag("library_export_zip_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Archive,
                                contentDescription = stringResource(R.string.library_export_zip),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Box {
                            IconButton(
                                onClick = { showSortMenu = true },
                                modifier = Modifier.testTag("library_sort_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Sort,
                                    contentDescription = stringResource(R.string.library_sort_newest),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false }
                            ) {
                                listOf(
                                    SortOrder.NEWEST to R.string.library_sort_newest,
                                    SortOrder.OLDEST to R.string.library_sort_oldest,
                                    SortOrder.LONGEST to R.string.library_sort_longest,
                                    SortOrder.LARGEST to R.string.library_sort_largest
                                ).forEach { (order, labelRes) ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = stringResource(labelRes),
                                                fontWeight = if (filter.sortOrder == order) {
                                                    FontWeight.Bold
                                                } else {
                                                    FontWeight.Normal
                                                }
                                            )
                                        },
                                        onClick = {
                                            onSetSortOrder(order)
                                            showSortMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Search Bar
            OutlinedTextField(
                value = filter.query,
                onValueChange = onSearchChange,
                placeholder = {
                    Text(
                        text = stringResource(R.string.library_search_hint),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = {
                    if (filter.query.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.library_clear_search_cd)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("library_search_input")
            )

            // Folder & Trash filter chips
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = !filter.showTrash && filter.selectedFolderId == null,
                        onClick = {
                            onSetShowTrash(false)
                            onSelectFolder(null)
                        },
                        label = { Text(stringResource(R.string.library_filter_all)) },
                        modifier = Modifier.testTag("filter_chip_all")
                    )
                }

                items(folders, key = { it.id }) { folder ->
                    FilterChip(
                        selected = !filter.showTrash && filter.selectedFolderId == folder.id,
                        onClick = { onSelectFolder(folder.id) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Folder,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                text = folder.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }

                item {
                    val trashLabel = if (trashedCount > 0) {
                        "${stringResource(R.string.library_filter_trash)} ($trashedCount)"
                    } else {
                        stringResource(R.string.library_filter_trash)
                    }
                    FilterChip(
                        selected = filter.showTrash,
                        onClick = { onSetShowTrash(!filter.showTrash) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(trashLabel) },
                        modifier = Modifier.testTag("filter_chip_trash")
                    )
                }
            }

            if (recordings.isEmpty()) {
                EmptyLibraryState(
                    isTrash = filter.showTrash,
                    isSearching = filter.query.isNotBlank(),
                    modifier = Modifier.weight(1f)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 6.dp,
                        bottom = 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(recordings, key = { it.id }) { recording ->
                        val isCurrentTrack = playbackState.recordingId == recording.id
                        val isPlaying = isCurrentTrack && playbackState.isPlaying
                        val positionMs = if (isCurrentTrack) playbackState.positionMs else 0L
                        val isSelected = recording.id in filter.selectedIds

                        RecordingItemCard(
                            recording = recording,
                            folderName = recording.folderId?.let { folderNameMap[it] },
                            formattedDate = FormatUtils.formatDateTime(recording.createdAt, locale),
                            isTrash = filter.showTrash,
                            isCurrentTrack = isCurrentTrack,
                            isPlaying = isPlaying,
                            playbackPositionMs = positionMs,
                            isSelected = isSelected,
                            selectionMode = filter.selectionMode,
                            onCardClick = {
                                if (filter.selectionMode) {
                                    onToggleSelect(recording.id)
                                }
                            },
                            onCardLongClick = {
                                if (!filter.showTrash) {
                                    onToggleSelect(recording.id)
                                }
                            },
                            onTogglePlay = { onTogglePlay(recording) },
                            onSeekTo = { posMs -> onSeekTo(recording, posMs) },
                            onRename = { renameTarget = recording },
                            onMoveFolder = { moveTarget = recording },
                            onShare = { onShare(recording) },
                            onMoveToTrash = { onMoveToTrash(recording) },
                            onRestore = { onRestoreFromTrash(recording) },
                            onDeletePermanently = { permDeleteTarget = recording }
                        )
                    }
                }
            }
        }
    }

    // Create Folder Dialog
    if (showNewFolderDialog) {
        var folderName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text(stringResource(R.string.library_new_folder)) },
            text = {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.library_folder_name_hint)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_folder_name_input")
                )
            },
            confirmButton = {
                Button(
                    enabled = folderName.isNotBlank(),
                    onClick = {
                        onCreateFolder(folderName)
                        showNewFolderDialog = false
                    },
                    modifier = Modifier.testTag("confirm_create_folder_button")
                ) {
                    Text(stringResource(R.string.library_create))
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) {
                    Text(stringResource(R.string.library_cancel))
                }
            }
        )
    }

    // Rename Dialog
    renameTarget?.let { target ->
        var newTitle by remember(target.id) { mutableStateOf(target.title) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(stringResource(R.string.library_rename_title)) },
            text = {
                OutlinedTextField(
                    value = newTitle,
                    onValueChange = { newTitle = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.library_rename_hint)) },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = newTitle.isNotBlank(),
                    onClick = {
                        onRenameRecording(target.id, newTitle)
                        renameTarget = null
                    }
                ) {
                    Text(stringResource(R.string.library_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text(stringResource(R.string.library_cancel))
                }
            }
        )
    }

    // Move to Folder Dialog
    moveTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { moveTarget = null },
            title = { Text(stringResource(R.string.library_move_folder)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (target.folderId == null) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onMoveToFolder(target.id, null)
                                moveTarget = null
                            }
                    ) {
                        Text(
                            text = stringResource(R.string.library_folder_default),
                            modifier = Modifier.padding(14.dp),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                    folders.forEach { folder ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (target.folderId == folder.id) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onMoveToFolder(target.id, folder.id)
                                    moveTarget = null
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(folder.name, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { moveTarget = null }) {
                    Text(stringResource(R.string.library_close))
                }
            }
        )
    }

    // Permanent Delete Confirm
    permDeleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { permDeleteTarget = null },
            title = { Text(stringResource(R.string.library_delete_perm_title)) },
            text = { Text(stringResource(R.string.library_delete_perm_body, target.title)) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePermanently(target)
                        permDeleteTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(stringResource(R.string.library_delete_permanently))
                }
            },
            dismissButton = {
                TextButton(onClick = { permDeleteTarget = null }) {
                    Text(stringResource(R.string.library_cancel))
                }
            }
        )
    }

    // Empty Trash Confirm
    if (showEmptyTrashDialog) {
        AlertDialog(
            onDismissRequest = { showEmptyTrashDialog = false },
            title = { Text(stringResource(R.string.library_empty_trash_confirm_title)) },
            text = { Text(stringResource(R.string.library_empty_trash_confirm_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        onEmptyTrash()
                        showEmptyTrashDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(stringResource(R.string.library_empty_trash))
                }
            },
            dismissButton = {
                TextButton(onClick = { showEmptyTrashDialog = false }) {
                    Text(stringResource(R.string.library_cancel))
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecordingItemCard(
    recording: RecordingEntity,
    folderName: String?,
    formattedDate: String,
    isTrash: Boolean,
    isCurrentTrack: Boolean,
    isPlaying: Boolean,
    playbackPositionMs: Long,
    isSelected: Boolean,
    selectionMode: Boolean,
    onCardClick: () -> Unit,
    onCardLongClick: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onRename: () -> Unit,
    onMoveFolder: () -> Unit,
    onShare: () -> Unit,
    onMoveToTrash: () -> Unit,
    onRestore: () -> Unit,
    onDeletePermanently: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    val markers = remember(recording.markersJson) { AudioMarker.fromJson(recording.markersJson) }
    val format = remember(recording.formatName) { AudioFormat.fromName(recording.formatName) }
    val progress = if (recording.durationMs > 0L) {
        (playbackPositionMs.toFloat() / recording.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val borderColor by animateColorAsState(
        targetValue = when {
            isSelected -> MaterialTheme.colorScheme.primary
            isCurrentTrack -> SadaTheme.extendedColors.playbackWave.copy(alpha = 0.65f)
            else -> MaterialTheme.colorScheme.outlineVariant
        },
        label = "card_border"
    )

    val containerColor = when {
        isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f)
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        border = BorderStroke(if (isSelected || isCurrentTrack) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(
                onClick = onCardClick,
                onLongClick = onCardLongClick
            )
            .testTag("recording_card_${recording.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Top Row: Title + Metadata + Overflow Menu
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                if (selectionMode) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline
                        },
                        modifier = Modifier
                            .padding(end = 10.dp, top = 2.dp)
                            .size(22.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = recording.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = formattedDate,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Format Badge
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = format.shortLabel,
                        style = MonoBadgeTextStyle,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Box {
                    IconButton(
                        onClick = { showMenu = true },
                        modifier = Modifier.testTag("recording_more_${recording.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.library_more_cd),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
                        if (isTrash) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.library_restore)) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.RestoreFromTrash, contentDescription = null)
                                },
                                onClick = {
                                    showMenu = false
                                    onRestore()
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        stringResource(R.string.library_delete_permanently),
                                        color = MaterialTheme.colorScheme.error
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.DeleteForever,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    onDeletePermanently()
                                }
                            )
                        } else {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.library_rename)) },
                                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    onRename()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.library_move_folder)) },
                                leadingIcon = { Icon(Icons.Rounded.DriveFileMove, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    onMoveFolder()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.library_share)) },
                                leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    onShare()
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        stringResource(R.string.library_delete),
                                        color = MaterialTheme.colorScheme.error
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    onMoveToTrash()
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Inline Mini Waveform Player Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (isPlaying) {
                        SadaTheme.extendedColors.playbackWave
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    border = BorderStroke(
                        1.dp,
                        if (isPlaying) {
                            SadaTheme.extendedColors.playbackWave
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    )
                ) {
                    IconButton(
                        onClick = onTogglePlay,
                        modifier = Modifier.testTag("play_button_${recording.id}")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(
                                if (isPlaying) R.string.library_pause_cd else R.string.library_play_cd
                            ),
                            tint = if (isPlaying) {
                                MaterialTheme.colorScheme.onSecondary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    MiniPlaybackWaveform(
                        encodedPeaks = recording.waveformPeaks,
                        progressFraction = progress,
                        durationMs = recording.durationMs,
                        markers = markers,
                        onSeekFraction = { frac ->
                            val targetMs = (frac * recording.durationMs).toLong()
                            onSeekTo(targetMs)
                        }
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isCurrentTrack) {
                                "${FormatUtils.formatDurationShort(playbackPositionMs)} / ${
                                    FormatUtils.formatDurationShort(recording.durationMs)
                                }"
                            } else {
                                FormatUtils.formatDurationShort(recording.durationMs)
                            },
                            style = MonoBadgeTextStyle,
                            color = if (isCurrentTrack) {
                                SadaTheme.extendedColors.playbackWave
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (folderName != null) {
                                Text(
                                    text = folderName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = FormatUtils.formatBytes(recording.fileSizeBytes),
                                style = MonoBadgeTextStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Tappable Bookmark Marker Chips
            AnimatedVisibility(visible = markers.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier.padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(markers) { marker ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable { onSeekTo(marker.timestampMs) }
                        ) {
                            Text(
                                text = "◆ ${FormatUtils.formatDurationShort(marker.timestampMs)}",
                                style = MonoBadgeTextStyle,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyLibraryState(
    isTrash: Boolean,
    isSearching: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Icon(
                imageVector = if (isTrash) Icons.Rounded.DeleteOutline else Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.78f),
                modifier = Modifier
                    .padding(24.dp)
                    .size(40.dp)
            )
        }
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = when {
                isSearching -> stringResource(R.string.library_no_results)
                isTrash -> stringResource(R.string.library_trash_empty_title)
                else -> stringResource(R.string.library_empty_title)
            },
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        if (!isSearching) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(
                    if (isTrash) R.string.library_trash_empty_subtitle else R.string.library_empty_subtitle
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
