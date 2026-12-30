package com.example.ui.screens

import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AudioChannelMode
import com.example.data.model.AudioFormat
import com.example.data.model.LanguageMode
import com.example.data.model.NamingPattern
import com.example.data.model.RecordingSettings
import com.example.data.model.StorageInfo
import com.example.data.model.StorageMode
import com.example.data.model.StorageWarningLevel
import com.example.data.model.ThemeMode
import com.example.ui.theme.MonoBadgeTextStyle
import com.example.ui.theme.SadaTheme
import com.example.util.FormatUtils

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: RecordingSettings,
    storageInfo: StorageInfo,
    previewFileName: String,
    onSetFormat: (AudioFormat) -> Unit,
    onSetSampleRate: (Int) -> Unit,
    onSetBitrate: (Int) -> Unit,
    onSetChannelMode: (AudioChannelMode) -> Unit,
    onSetStorageMode: (StorageMode) -> Unit,
    onSafFolderPicked: (Uri) -> Unit,
    onSetNamingPattern: (NamingPattern) -> Unit,
    onSetNamingPrefix: (String) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetDynamicColor: (Boolean) -> Unit,
    onSetHapticsEnabled: (Boolean) -> Unit,
    onSetLanguageMode: (LanguageMode) -> Unit,
    onExportAllZip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val safFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            onSafFolderPicked(uri)
        }
    }

    var prefixDraft by remember(settings.namingPrefix) { mutableStateOf(settings.namingPrefix) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                )
            }

            // 1. Audio Format & Quality
            item {
                SettingsSectionCard(
                    title = stringResource(R.string.settings_section_audio),
                    icon = Icons.Rounded.GraphicEq
                ) {
                    SettingLabel(stringResource(R.string.settings_format))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FormatRadioRow(
                            title = stringResource(R.string.settings_format_m4a),
                            selected = settings.format == AudioFormat.M4A,
                            testTag = "format_m4a",
                            onClick = { onSetFormat(AudioFormat.M4A) }
                        )
                        FormatRadioRow(
                            title = stringResource(R.string.settings_format_wav),
                            selected = settings.format == AudioFormat.WAV,
                            testTag = "format_wav",
                            onClick = { onSetFormat(AudioFormat.WAV) }
                        )
                        FormatRadioRow(
                            title = stringResource(R.string.settings_format_opus),
                            selected = settings.format == AudioFormat.OPUS,
                            testTag = "format_opus",
                            onClick = { onSetFormat(AudioFormat.OPUS) }
                        )
                    }

                    HorizontalDivider(
                        color = SadaTheme.extendedColors.subtleDivider,
                        modifier = Modifier.padding(vertical = 10.dp)
                    )

                    SettingLabel(stringResource(R.string.settings_sample_rate))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(16000, 44100, 48000).forEach { rate ->
                            FilterChip(
                                selected = settings.sampleRate == rate,
                                onClick = { onSetSampleRate(rate) },
                                label = {
                                    Text(
                                        text = "${FormatUtils.formatSampleRateKhz(rate)} kHz",
                                        style = MonoBadgeTextStyle
                                    )
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    SettingLabel(stringResource(R.string.settings_bitrate))
                    if (settings.format == AudioFormat.WAV) {
                        Text(
                            text = stringResource(R.string.settings_bitrate_na_wav),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(64000, 128000, 192000, 256000).forEach { br ->
                                FilterChip(
                                    selected = settings.bitrate == br,
                                    onClick = { onSetBitrate(br) },
                                    label = {
                                        Text(
                                            text = FormatUtils.formatBitrateKbps(br),
                                            style = MonoBadgeTextStyle
                                        )
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    SettingLabel(stringResource(R.string.settings_channels))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = settings.channelMode == AudioChannelMode.MONO,
                            onClick = { onSetChannelMode(AudioChannelMode.MONO) },
                            label = { Text(stringResource(R.string.record_mono)) }
                        )
                        FilterChip(
                            selected = settings.channelMode == AudioChannelMode.STEREO,
                            onClick = { onSetChannelMode(AudioChannelMode.STEREO) },
                            label = { Text(stringResource(R.string.record_stereo)) }
                        )
                    }
                }
            }

            // 2. Storage & Files
            item {
                SettingsSectionCard(
                    title = stringResource(R.string.settings_section_storage),
                    icon = Icons.Rounded.Storage
                ) {
                    val usedRatio = if (storageInfo.totalBytes > 0L) {
                        ((storageInfo.totalBytes - storageInfo.availableBytes).toFloat() /
                            storageInfo.totalBytes.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    val barColor = when (storageInfo.warningLevel) {
                        StorageWarningLevel.CRITICAL -> MaterialTheme.colorScheme.error
                        StorageWarningLevel.LOW -> SadaTheme.extendedColors.recordPaused
                        StorageWarningLevel.NORMAL -> SadaTheme.extendedColors.playbackWave
                    }

                    Text(
                        text = stringResource(
                            R.string.settings_storage_summary,
                            FormatUtils.formatBytes(storageInfo.usedByRecordingsBytes),
                            FormatUtils.formatBytes(storageInfo.availableBytes)
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { usedRatio },
                        color = barColor,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        strokeCap = StrokeCap.Round,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(50))
                    )

                    Spacer(modifier = Modifier.height(14.dp))
                    SettingLabel(stringResource(R.string.settings_storage_location))

                    StorageOptionRow(
                        icon = Icons.Rounded.Storage,
                        title = stringResource(R.string.settings_storage_internal),
                        subtitle = stringResource(R.string.settings_storage_internal_desc),
                        selected = settings.storageMode == StorageMode.INTERNAL,
                        onClick = { onSetStorageMode(StorageMode.INTERNAL) }
                    )

                    StorageOptionRow(
                        icon = Icons.Rounded.FolderOpen,
                        title = stringResource(R.string.settings_storage_saf),
                        subtitle = settings.safDisplayName?.let {
                            stringResource(R.string.settings_storage_folder_selected, it)
                        } ?: stringResource(R.string.settings_storage_saf_desc),
                        selected = settings.storageMode == StorageMode.SAF,
                        onClick = {
                            if (settings.safTreeUri != null) {
                                onSetStorageMode(StorageMode.SAF)
                            } else {
                                safFolderLauncher.launch(null)
                            }
                        }
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 48.dp, bottom = 6.dp)
                    ) {
                        OutlinedButton(
                            onClick = { safFolderLauncher.launch(null) },
                            modifier = Modifier.testTag("pick_saf_folder_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(stringResource(R.string.settings_storage_pick_folder))
                        }
                    }

                    StorageOptionRow(
                        icon = Icons.Rounded.SdStorage,
                        title = stringResource(R.string.settings_storage_sd),
                        subtitle = stringResource(R.string.settings_storage_sd_desc),
                        selected = settings.storageMode == StorageMode.SD_EXTERNAL,
                        onClick = { onSetStorageMode(StorageMode.SD_EXTERNAL) }
                    )
                }
            }

            // 3. File Naming
            item {
                SettingsSectionCard(
                    title = stringResource(R.string.settings_section_naming),
                    icon = Icons.Rounded.TextFields
                ) {
                    FormatRadioRow(
                        title = stringResource(R.string.settings_naming_datetime),
                        selected = settings.namingPattern == NamingPattern.DATE_TIME,
                        testTag = "naming_datetime",
                        onClick = { onSetNamingPattern(NamingPattern.DATE_TIME) }
                    )
                    FormatRadioRow(
                        title = stringResource(R.string.settings_naming_prefix_date),
                        selected = settings.namingPattern == NamingPattern.PREFIX_DATE,
                        testTag = "naming_prefix_date",
                        onClick = { onSetNamingPattern(NamingPattern.PREFIX_DATE) }
                    )
                    FormatRadioRow(
                        title = stringResource(R.string.settings_naming_counter),
                        selected = settings.namingPattern == NamingPattern.SEQUENTIAL,
                        testTag = "naming_sequential",
                        onClick = { onSetNamingPattern(NamingPattern.SEQUENTIAL) }
                    )

                    if (settings.namingPattern != NamingPattern.DATE_TIME) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = prefixDraft,
                            onValueChange = {
                                prefixDraft = it
                                onSetNamingPrefix(it)
                            },
                            label = { Text(stringResource(R.string.settings_naming_prefix)) },
                            placeholder = { Text(stringResource(R.string.settings_naming_prefix_hint)) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.settings_naming_preview, previewFileName),
                            style = MonoBadgeTextStyle,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 4. Appearance & Language
            item {
                SettingsSectionCard(
                    title = stringResource(R.string.settings_section_appearance),
                    icon = Icons.Rounded.Palette
                ) {
                    SettingLabel(stringResource(R.string.settings_theme))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = settings.themeMode == ThemeMode.DARK,
                            onClick = { onSetThemeMode(ThemeMode.DARK) },
                            label = { Text(stringResource(R.string.settings_theme_dark)) },
                            modifier = Modifier.testTag("theme_dark_chip")
                        )
                        FilterChip(
                            selected = settings.themeMode == ThemeMode.LIGHT,
                            onClick = { onSetThemeMode(ThemeMode.LIGHT) },
                            label = { Text(stringResource(R.string.settings_theme_light)) },
                            modifier = Modifier.testTag("theme_light_chip")
                        )
                        FilterChip(
                            selected = settings.themeMode == ThemeMode.SYSTEM,
                            onClick = { onSetThemeMode(ThemeMode.SYSTEM) },
                            label = { Text(stringResource(R.string.settings_theme_system)) },
                            modifier = Modifier.testTag("theme_system_chip")
                        )
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Spacer(modifier = Modifier.height(8.dp))
                        SwitchSettingRow(
                            title = stringResource(R.string.settings_dynamic_color),
                            subtitle = stringResource(R.string.settings_dynamic_color_desc),
                            checked = settings.dynamicColor,
                            onCheckedChange = onSetDynamicColor
                        )
                    }

                    SwitchSettingRow(
                        title = stringResource(R.string.settings_haptics),
                        subtitle = stringResource(R.string.settings_haptics_desc),
                        checked = settings.hapticsEnabled,
                        onCheckedChange = onSetHapticsEnabled
                    )

                    HorizontalDivider(
                        color = SadaTheme.extendedColors.subtleDivider,
                        modifier = Modifier.padding(vertical = 10.dp)
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Language,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        SettingLabel(stringResource(R.string.settings_language))
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = settings.languageMode == LanguageMode.SYSTEM,
                            onClick = { onSetLanguageMode(LanguageMode.SYSTEM) },
                            label = { Text(stringResource(R.string.settings_lang_system)) },
                            modifier = Modifier.testTag("lang_system_chip")
                        )
                        FilterChip(
                            selected = settings.languageMode == LanguageMode.ARABIC,
                            onClick = { onSetLanguageMode(LanguageMode.ARABIC) },
                            label = { Text(stringResource(R.string.settings_lang_ar)) },
                            modifier = Modifier.testTag("lang_ar_chip")
                        )
                        FilterChip(
                            selected = settings.languageMode == LanguageMode.ENGLISH,
                            onClick = { onSetLanguageMode(LanguageMode.ENGLISH) },
                            label = { Text(stringResource(R.string.settings_lang_en)) },
                            modifier = Modifier.testTag("lang_en_chip")
                        )
                    }
                }
            }

            // 5. Backup & Cloud Sync
            item {
                SettingsSectionCard(
                    title = stringResource(R.string.settings_section_backup),
                    icon = Icons.Rounded.Archive
                ) {
                    Text(
                        text = stringResource(R.string.settings_export_all_zip_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = onExportAllZip,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_export_zip_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Archive,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(stringResource(R.string.settings_export_all_zip))
                    }

                    HorizontalDivider(
                        color = SadaTheme.extendedColors.subtleDivider,
                        modifier = Modifier.padding(vertical = 14.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudQueue,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_cloud_sync_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_cloud_sync_badge),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.settings_cloud_sync_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.settings_trash_retention),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                Text(
                    text = stringResource(R.string.settings_architecture_info),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(bottom = 12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(7.dp)
                            .size(18.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            content()
        }
    }
}

@Composable
private fun SettingLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(bottom = 6.dp)
    )
}

@Composable
private fun FormatRadioRow(
    title: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun StorageOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(end = 10.dp)
                .size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SwitchSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
