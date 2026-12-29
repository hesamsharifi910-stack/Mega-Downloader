package com.hesam.megadownloader.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.hesam.megadownloader.R
import com.hesam.megadownloader.data.local.DownloadRecord
import com.hesam.megadownloader.data.model.ContentType
import com.hesam.megadownloader.data.model.FormatUtils
import com.hesam.megadownloader.data.model.SortMode
import com.hesam.megadownloader.ui.components.GlassCard
import com.hesam.megadownloader.ui.theme.LocalMegaColors

/**
 * Managed Downloads screen (Sections 20 - 24):
 * - Displays only Mega Downloader files (Videos, Music, Images, Files)
 * - Search by file name
 * - Single sorting button switching Date -> Size -> Name
 * - Per-item menu: Open/View, Share, Rename, Information (with Original download URL), Delete
 */
@Composable
fun DownloadsScreen(
    items: List<DownloadRecord>,
    totalCount: Int,
    missingRecordIds: Set<Long>,
    searchQuery: String,
    selectedCategory: ContentType?,
    sortMode: SortMode,
    onReconcileFiles: () -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectCategory: (ContentType?) -> Unit,
    onCycleSortMode: () -> Unit,
    onOpenFile: (DownloadRecord) -> Unit,
    onShareFile: (DownloadRecord) -> Unit,
    onRenameFile: (DownloadRecord, String) -> Unit,
    onDeleteFile: (DownloadRecord) -> Unit,
    onCopiedMessage: () -> Unit,
    onBack: () -> Unit
) {
    val megaColors = LocalMegaColors.current
    val context = LocalContext.current

    androidx.compose.runtime.LaunchedEffect(totalCount) {
        onReconcileFiles()
    }

    var infoRecord by remember { mutableStateOf<DownloadRecord?>(null) }
    var renameRecord by remember { mutableStateOf<DownloadRecord?>(null) }
    var deleteRecord by remember { mutableStateOf<DownloadRecord?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("downloads_back_button")) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back)
                    )
                }
                Text(
                    text = stringResource(R.string.downloads_title),
                    style = MaterialTheme.typography.titleLarge
                )
                Spacer(modifier = Modifier.size(48.dp))
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Search bar + single cycling Sort button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("downloads_search_input"),
                    placeholder = { Text(stringResource(R.string.downloads_search_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(
                                    imageVector = Icons.Rounded.Clear,
                                    contentDescription = stringResource(R.string.cd_clear_url),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = megaColors.brandGreen,
                        unfocusedBorderColor = megaColors.glassBorder,
                        focusedContainerColor = megaColors.glassSurface,
                        unfocusedContainerColor = megaColors.glassSurface
                    )
                )

                OutlinedButton(
                    onClick = onCycleSortMode,
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("downloads_sort_button"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Sort,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(sortMode.labelRes()),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Category Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CategoryFilterChip(
                    label = stringResource(R.string.downloads_category_all),
                    selected = selectedCategory == null,
                    onClick = { onSelectCategory(null) }
                )
                CategoryFilterChip(
                    label = stringResource(R.string.downloads_category_videos),
                    selected = selectedCategory == ContentType.VIDEO,
                    onClick = { onSelectCategory(ContentType.VIDEO) }
                )
                CategoryFilterChip(
                    label = stringResource(R.string.downloads_category_music),
                    selected = selectedCategory == ContentType.AUDIO,
                    onClick = { onSelectCategory(ContentType.AUDIO) }
                )
                CategoryFilterChip(
                    label = stringResource(R.string.downloads_category_images),
                    selected = selectedCategory == ContentType.IMAGE,
                    onClick = { onSelectCategory(ContentType.IMAGE) }
                )
                CategoryFilterChip(
                    label = stringResource(R.string.downloads_category_files),
                    selected = selectedCategory == ContentType.FILE,
                    onClick = { onSelectCategory(ContentType.FILE) }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (items.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(0.92f),
                        contentPadding = 28.dp
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (totalCount == 0) Icons.Rounded.FolderOpen
                                else Icons.Rounded.Search,
                                contentDescription = null,
                                tint = megaColors.brandGreen,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = if (totalCount == 0) stringResource(R.string.downloads_empty_title)
                                else stringResource(R.string.downloads_search_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = if (totalCount == 0) stringResource(R.string.downloads_empty_desc)
                                else stringResource(R.string.downloads_search_empty_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(items = items, key = { it.id }) { record ->
                        DownloadItemCard(
                            record = record,
                            isMissing = record.id in missingRecordIds,
                            onOpen = { onOpenFile(record) },
                            onShare = { onShareFile(record) },
                            onRename = { renameRecord = record },
                            onInfo = { infoRecord = record },
                            onDelete = { deleteRecord = record }
                        )
                    }
                }
            }
        }
    }

    // File Information Dialog (includes Original download URL)
    infoRecord?.let { record ->
        AlertDialog(
            onDismissRequest = { infoRecord = null },
            title = { Text(stringResource(R.string.dialog_info_title)) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InfoRow(stringResource(R.string.info_file_name), record.fileName)
                    InfoRow(stringResource(R.string.info_file_size), FormatUtils.formatBytes(record.sizeBytes))
                    InfoRow(stringResource(R.string.info_file_type), stringResource(record.contentType.labelRes()))
                    InfoRow(stringResource(R.string.info_format), record.format)
                    InfoRow(stringResource(R.string.info_quality), record.quality)
                    val durLabel = FormatUtils.formatDuration(record.durationSeconds)
                    if (durLabel.isNotBlank()) {
                        InfoRow(stringResource(R.string.info_duration), durLabel)
                    }
                    if (!record.engineVersion.isNullOrBlank()) {
                        InfoRow(stringResource(R.string.info_engine_version), record.engineVersion)
                    }
                    InfoRow(stringResource(R.string.info_date), FormatUtils.formatDate(record.downloadDateMillis))
                    InfoRow(stringResource(R.string.info_local_path), record.localPathDisplay)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.info_original_url),
                            style = MaterialTheme.typography.labelMedium,
                            color = megaColors.brandGreen
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = record.originalUrl,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            IconButton(
                                onClick = {
                                    val cm = context.getSystemService(ClipboardManager::class.java)
                                    cm?.setPrimaryClip(ClipData.newPlainText("url", record.originalUrl))
                                    onCopiedMessage()
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = stringResource(R.string.cd_copy_url),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { infoRecord = null }) {
                    Text(stringResource(R.string.dialog_close))
                }
            }
        )
    }

    // Rename Dialog
    renameRecord?.let { record ->
        var newName by remember(record.id) { mutableStateOf(record.fileName) }
        AlertDialog(
            onDismissRequest = { renameRecord = null },
            title = { Text(stringResource(R.string.dialog_rename_title)) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.dialog_rename_hint)) },
                    shape = RoundedCornerShape(14.dp)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameFile(record, newName)
                        renameRecord = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = megaColors.brandGreen)
                ) {
                    Text(stringResource(R.string.dialog_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { renameRecord = null }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }

    // Delete Confirmation Dialog
    deleteRecord?.let { record ->
        AlertDialog(
            onDismissRequest = { deleteRecord = null },
            title = { Text(stringResource(R.string.dialog_delete_title)) },
            text = { Text(stringResource(R.string.dialog_delete_msg, record.fileName)) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteFile(record)
                        deleteRecord = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteRecord = null }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }
}

@Composable
private fun CategoryFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val megaColors = LocalMegaColors.current
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        shape = RoundedCornerShape(50),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = megaColors.brandGreen.copy(alpha = 0.18f),
            selectedLabelColor = megaColors.brandGreen
        )
    )
}

@Composable
private fun DownloadItemCard(
    record: DownloadRecord,
    isMissing: Boolean,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onInfo: () -> Unit,
    onDelete: () -> Unit
) {
    val megaColors = LocalMegaColors.current
    var menuExpanded by remember { mutableStateOf(false) }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("download_item_card_${record.id}"),
        shape = RoundedCornerShape(20.dp),
        contentPadding = 12.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!record.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = record.thumbnailUrl,
                    contentDescription = record.fileName,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(14.dp)),
                    contentScale = ContentScale.Crop
                )
            } else {
                val icon = when (record.contentType) {
                    ContentType.VIDEO -> Icons.Rounded.VideoLibrary
                    ContentType.AUDIO -> Icons.Rounded.AudioFile
                    ContentType.IMAGE -> Icons.Rounded.Image
                    ContentType.FILE -> Icons.Rounded.InsertDriveFile
                }
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(megaColors.brandGreen.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = megaColors.brandGreen,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.fileName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${FormatUtils.formatBytes(record.sizeBytes)}  •  ${record.format}  •  ${record.quality}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = FormatUtils.formatDate(record.downloadDateMillis),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (isMissing) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                    ) {
                        Text(
                            text = stringResource(R.string.downloads_file_missing_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("download_menu_${record.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.cd_more_actions)
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_open)) },
                        leadingIcon = { Icon(Icons.Rounded.OpenInNew, null) },
                        onClick = { menuExpanded = false; onOpen() }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_share)) },
                        leadingIcon = { Icon(Icons.Rounded.Share, null) },
                        onClick = { menuExpanded = false; onShare() }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_rename)) },
                        leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, null) },
                        onClick = { menuExpanded = false; onRename() }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_info)) },
                        leadingIcon = { Icon(Icons.Rounded.Info, null) },
                        onClick = { menuExpanded = false; onInfo() }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.action_delete),
                                color = MaterialTheme.colorScheme.error
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        onClick = { menuExpanded = false; onDelete() }
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
        )
    }
}
