package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import com.example.R
import com.example.reaction.ReactionCaptureMode
import com.example.reaction.ReactionStage
import com.example.reaction.ReactionViewModel
import com.example.ui.screens.reaction.ReactionMergingView
import com.example.ui.screens.reaction.ReactionReviewView
import com.example.ui.screens.reaction.ReactionSetupView
import com.example.ui.screens.reaction.ReactionStudioView
import com.example.ui.theme.SadaTheme
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun ReactionScreen(
    viewModel: ReactionViewModel,
    onShowMessage: (String) -> Unit,
    onLaunchShareIntent: (Intent) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activityContext = SadaTheme.localeInfo.activityContext

    var showPermRationale by remember { mutableStateOf(false) }
    var showPermDeniedDialog by remember { mutableStateOf(false) }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                activityContext.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
            viewModel.onReferenceVideoPicked(uri)
        }
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val needsCamera = state.captureMode == ReactionCaptureMode.VIDEO_AND_AUDIO
        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val camGranted = !needsCamera ||
            results[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

        if (micGranted && camGranted) {
            viewModel.openStudio()
        } else {
            showPermDeniedDialog = true
        }
    }

    val requestStudioAccess = {
        val needsCamera = state.captureMode == ReactionCaptureMode.VIDEO_AND_AUDIO
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val hasCam = !needsCamera || ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        if (hasMic && hasCam) {
            viewModel.openStudio()
        } else {
            showPermRationale = true
        }
    }

    BackHandler(enabled = state.stage != ReactionStage.SETUP) {
        when (state.stage) {
            ReactionStage.STUDIO -> viewModel.backToSetup()
            ReactionStage.MERGING -> viewModel.cancelMerge()
            ReactionStage.REVIEW -> viewModel.backToSetup()
            ReactionStage.SETUP -> Unit
        }
    }

    when (state.stage) {
        ReactionStage.SETUP -> ReactionSetupView(
            state = state,
            onPickVideo = { videoPickerLauncher.launch(arrayOf("video/*")) },
            onSelectLayout = viewModel::setLayout,
            onSelectAspectRatio = viewModel::setAspectRatio,
            onSelectPipShape = viewModel::setPipShape,
            onSelectCaptureMode = viewModel::setCaptureMode,
            onSelectResolution = viewModel::setResolution,
            onOpenStudio = requestStudioAccess,
            modifier = modifier
        )

        ReactionStage.STUDIO -> ReactionStudioView(
            state = state,
            onBackToSetup = viewModel::backToSetup,
            onToggleCamera = viewModel::toggleCamera,
            onToggleMicMute = viewModel::toggleMicMute,
            onSetReferenceVolume = viewModel::setReferenceVolume,
            onSetAutoDucking = viewModel::setAutoDucking,
            onUpdatePipPosition = viewModel::updatePipPosition,
            onStartCountdownAndRecord = viewModel::startCountdownAndRecord,
            onPauseRecording = viewModel::pauseRecording,
            onResumeRecording = viewModel::resumeRecording,
            onStopAudioOnly = viewModel::stopAudioOnlyAndMerge,
            onCameraVideoFinalized = { file -> viewModel.onReactionCaptureFinalized(file) },
            onCaptureError = { msg ->
                viewModel.reportError(msg)
                onShowMessage(context.getString(R.string.reaction_capture_error, msg))
            },
            onMarkCameraStopped = viewModel::markCaptureStoppedForCameraX,
            modifier = modifier
        )

        ReactionStage.MERGING -> ReactionMergingView(
            progress = state.mergeProgress,
            onCancel = {
                viewModel.cancelMerge()
                onShowMessage(context.getString(R.string.reaction_merge_cancelled))
            },
            modifier = modifier
        )

        ReactionStage.REVIEW -> ReactionReviewView(
            state = state,
            onUpdateTrimRange = viewModel::updateTrimRange,
            onApplyTrim = viewModel::applyTrim,
            onSaveToMovies = {
                viewModel.saveExportedToMovies { result ->
                    result.onSuccess {
                        onShowMessage(context.getString(R.string.reaction_saved_movies))
                    }.onFailure { err ->
                        onShowMessage(
                            context.getString(R.string.reaction_save_failed, err.message ?: "Error")
                        )
                    }
                }
            },
            onShare = {
                viewModel.buildShareIntent()?.let(onLaunchShareIntent)
            },
            onNewReaction = viewModel::backToSetup,
            modifier = modifier
        )
    }

    if (showPermRationale) {
        val needsCamera = state.captureMode == ReactionCaptureMode.VIDEO_AND_AUDIO
        AlertDialog(
            onDismissRequest = { showPermRationale = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Videocam,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text(stringResource(R.string.reaction_perm_title)) },
            text = {
                Text(
                    stringResource(
                        if (needsCamera) R.string.reaction_perm_body else R.string.reaction_perm_audio_body
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPermRationale = false
                        val req = if (needsCamera) {
                            arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                        } else {
                            arrayOf(Manifest.permission.RECORD_AUDIO)
                        }
                        permissionsLauncher.launch(req)
                    }
                ) {
                    Text(stringResource(R.string.reaction_perm_allow))
                }
            },
            dismissButton = {
                TextButton(onClick = { showPermRationale = false }) {
                    Text(stringResource(R.string.perm_mic_not_now))
                }
            }
        )
    }

    if (showPermDeniedDialog) {
        AlertDialog(
            onDismissRequest = { showPermDeniedDialog = false },
            title = { Text(stringResource(R.string.reaction_perm_title)) },
            text = { Text(stringResource(R.string.reaction_perm_denied)) },
            confirmButton = {
                Button(
                    onClick = {
                        showPermDeniedDialog = false
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        }
                        activityContext.startActivity(intent)
                    }
                ) {
                    Text(stringResource(R.string.perm_open_settings))
                }
            },
            dismissButton = {
                TextButton(onClick = { showPermDeniedDialog = false }) {
                    Text(stringResource(R.string.library_close))
                }
            }
        )
    }

    state.errorMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = viewModel::clearError,
            title = { Text(stringResource(R.string.reaction_title)) },
            text = { Text(msg) },
            confirmButton = {
                TextButton(onClick = viewModel::clearError) {
                    Text(stringResource(R.string.library_close))
                }
            }
        )
    }
}
