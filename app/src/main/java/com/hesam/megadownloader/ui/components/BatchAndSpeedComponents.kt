package com.hesam.megadownloader.ui.components

import android.content.ClipboardManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hesam.megadownloader.R
import com.hesam.megadownloader.data.model.BatchItemStatus
import com.hesam.megadownloader.data.model.BatchQueueItem
import com.hesam.megadownloader.data.model.FormatUtils
import com.hesam.megadownloader.data.model.SpeedUnit
import com.hesam.megadownloader.ui.theme.HesamGreen
import com.hesam.megadownloader.ui.theme.HesamGreenBright
import com.hesam.megadownloader.ui.theme.LocalMegaColors
import com.hesam.megadownloader.ui.theme.VazirmatnFamily

@Composable
fun DownloadModeToggle(
    isBatchMode: Boolean,
    onSelectMode: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val megaColors = LocalMegaColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, megaColors.glassBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ModeSegment(
                label = stringResource(R.string.mode_single),
                selected = !isBatchMode,
                onClick = { onSelectMode(false) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("mode_single_button")
            )
            ModeSegment(
                label = stringResource(R.string.mode_batch),
                selected = isBatchMode,
                onClick = { onSelectMode(true) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("mode_batch_button")
            )
        }
    }
}

@Composable
private fun ModeSegment(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val megaColors = LocalMegaColors.current
    val bg by animateColorAsState(
        targetValue = if (selected) megaColors.brandGreen else Color.Transparent,
        animationSpec = tween(220),
        label = "mode_seg_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
        animationSpec = tween(220),
        label = "mode_seg_fg"
    )
    Surface(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = bg
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = VazirmatnFamily,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun BatchInputSection(
    batchInput: String,
    existingPendingUrls: Set<String>,
    onBatchInputChange: (String) -> Unit,
    onAddToQueue: () -> Unit
) {
    val context = LocalContext.current
    val megaColors = LocalMegaColors.current
    val summary = remember(batchInput, existingPendingUrls) {
        FormatUtils.parseBatchUrls(batchInput, existingPendingUrls)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            OutlinedTextField(
                value = batchInput,
                onValueChange = onBatchInputChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("batch_url_input_field"),
                placeholder = {
                    Text(
                        text = stringResource(R.string.batch_input_hint),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                    )
                },
                minLines = 3,
                maxLines = 6,
                shape = RoundedCornerShape(20.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = megaColors.brandGreen,
                    unfocusedBorderColor = megaColors.glassBorder,
                    focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)
                )
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    val cm = context.getSystemService(ClipboardManager::class.java)
                    val pasted = cm?.primaryClip?.getItemAt(0)
                        ?.coerceToText(context)?.toString()?.trim()
                    if (!pasted.isNullOrBlank()) {
                        val combined = if (batchInput.isBlank()) pasted else "$batchInput\n$pasted"
                        onBatchInputChange(combined)
                    }
                },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("batch_paste_button"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, megaColors.glassBorder)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentPaste,
                    contentDescription = null,
                    tint = megaColors.brandGreen,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.cd_paste_url),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            }
            if (batchInput.isNotEmpty()) {
                IconButton(
                    onClick = { onBatchInputChange("") },
                    modifier = Modifier.testTag("batch_clear_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Clear,
                        contentDescription = stringResource(R.string.cd_clear_url),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            if (batchInput.isNotBlank()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SummaryChip(
                        text = stringResource(R.string.batch_valid_count, summary.validUrls.size),
                        color = megaColors.brandGreen
                    )
                    if (summary.invalidCount > 0) {
                        SummaryChip(
                            text = stringResource(R.string.batch_invalid_count, summary.invalidCount),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    if (summary.duplicateCount > 0) {
                        SummaryChip(
                            text = stringResource(R.string.batch_duplicate_count, summary.duplicateCount),
                            color = megaColors.sunIcon
                        )
                    }
                }
            }
        }

        Text(
            text = stringResource(R.string.batch_default_quality_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        val canAdd = summary.validUrls.isNotEmpty()
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.horizontalGradient(
                        if (canAdd) listOf(HesamGreen, HesamGreenBright)
                        else listOf(
                            megaColors.brandGreen.copy(alpha = 0.4f),
                            megaColors.brandGreen.copy(alpha = 0.4f)
                        )
                    )
                )
                .clickable(enabled = canAdd, onClick = onAddToQueue)
                .testTag("batch_add_queue_button"),
            shape = RoundedCornerShape(18.dp),
            color = Color.Transparent
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (canAdd) {
                        "${stringResource(R.string.batch_add_to_queue)} (${summary.validUrls.size})"
                    } else {
                        stringResource(R.string.batch_add_to_queue)
                    },
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun SummaryChip(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.14f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun SpeedUnitTogglePill(
    unit: SpeedUnit,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val megaColors = LocalMegaColors.current
    val toggleDesc = stringResource(R.string.cd_toggle_speed_unit)
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .semantics { contentDescription = toggleDesc }
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onToggle)
            .testTag("speed_unit_toggle_pill"),
        shape = RoundedCornerShape(50),
        color = megaColors.brandGreen.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, megaColors.brandGreen.copy(alpha = 0.45f))
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(
                text = unit.shortLabel(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = VazirmatnFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = megaColors.brandGreen,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
fun SpeedSparklineChart(
    samples: List<Long>,
    peakBytesPerSec: Long,
    speedUnit: SpeedUnit,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val megaColors = LocalMegaColors.current
    val gridColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    val lineColor = megaColors.brandGreen

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.label_speed_chart),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val peakLabel = FormatUtils.formatSpeed(peakBytesPerSec, speedUnit)
            if (peakLabel.isNotBlank()) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = stringResource(R.string.label_speed_peak, peakLabel),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, megaColors.glassBorder),
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (samples.isEmpty()) {
                    Text(
                        text = stringResource(R.string.label_speed_waiting),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(62.dp)
                                .padding(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            val w = size.width
                            val h = size.height
                            if (w <= 0f || h <= 0f) return@Canvas

                            val maxVal = maxOf(peakBytesPerSec, samples.maxOrNull() ?: 1L, 1L).toFloat()

                            // Subtle top and mid hairlines
                            drawLine(
                                color = gridColor,
                                start = Offset(0f, h * 0.5f),
                                end = Offset(w, h * 0.5f),
                                strokeWidth = 1f
                            )
                            drawLine(
                                color = gridColor,
                                start = Offset(0f, h),
                                end = Offset(w, h),
                                strokeWidth = 1f
                            )

                            val count = samples.size
                            val points = if (count == 1) {
                                val y = h - ((samples[0].toFloat() / maxVal) * h).coerceIn(0f, h)
                                listOf(Offset(0f, y), Offset(w, y))
                            } else {
                                samples.mapIndexed { idx, value ->
                                    val x = (idx.toFloat() / (count - 1).toFloat()) * w
                                    val y = h - ((value.toFloat() / maxVal) * h).coerceIn(0f, h)
                                    Offset(x, y)
                                }
                            }

                            val strokePath = Path().apply {
                                moveTo(points.first().x, points.first().y)
                                for (i in 1 until points.size) {
                                    val prev = points[i - 1]
                                    val curr = points[i]
                                    val midX = (prev.x + curr.x) / 2f
                                    cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                                }
                            }

                            val fillPath = Path().apply {
                                addPath(strokePath)
                                lineTo(points.last().x, h)
                                lineTo(points.first().x, h)
                                close()
                            }

                            drawPath(
                                path = fillPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        lineColor.copy(alpha = if (isActive) 0.34f else 0.16f),
                                        lineColor.copy(alpha = 0.02f)
                                    )
                                )
                            )
                            drawPath(
                                path = strokePath,
                                color = if (isActive) lineColor else lineColor.copy(alpha = 0.65f),
                                style = Stroke(
                                    width = 2.5.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                            if (isActive) {
                                val last = points.last()
                                drawCircle(
                                    color = lineColor,
                                    radius = 4.dp.toPx(),
                                    center = last
                                )
                                drawCircle(
                                    color = Color.White,
                                    radius = 2.dp.toPx(),
                                    center = last
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BatchQueueCard(
    items: List<BatchQueueItem>,
    isBatchRunning: Boolean,
    isSingleActive: Boolean,
    speedUnit: SpeedUnit,
    onStartQueue: () -> Unit,
    onStopQueue: () -> Unit,
    onSkipCurrent: () -> Unit,
    onClearFinished: () -> Unit,
    onRemoveItem: (String) -> Unit,
    onRetryItem: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val megaColors = LocalMegaColors.current
    val completedCount = items.count { it.status == BatchItemStatus.COMPLETED }
    val pendingCount = items.count { it.status == BatchItemStatus.PENDING }
    val finishedCount = items.count { it.status.isFinished }

    GlassCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        contentPadding = 16.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.batch_queue_title),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.batch_queue_progress, completedCount, items.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (finishedCount > 0 && !isBatchRunning) {
                TextButton(
                    onClick = onClearFinished,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("batch_clear_finished_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.batch_clear_finished),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isBatchRunning) {
                OutlinedButton(
                    onClick = onSkipCurrent,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("batch_skip_current_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.batch_skip_current),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                Button(
                    onClick = onStopQueue,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("batch_stop_queue_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Stop,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.batch_stop_queue),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            } else if (pendingCount > 0) {
                Button(
                    onClick = onStartQueue,
                    enabled = !isSingleActive,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("batch_start_queue_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = megaColors.brandGreen)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${stringResource(R.string.batch_start_queue)} ($pendingCount)",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEachIndexed { index, item ->
                BatchQueueItemRow(
                    item = item,
                    speedUnit = speedUnit,
                    onRemove = { onRemoveItem(item.id) },
                    onRetry = { onRetryItem(item.id) }
                )
                if (index < items.lastIndex) {
                    HorizontalDivider(color = megaColors.glassBorder.copy(alpha = 0.55f))
                }
            }
        }
    }
}

@Composable
private fun BatchQueueItemRow(
    item: BatchQueueItem,
    speedUnit: SpeedUnit,
    onRemove: () -> Unit,
    onRetry: () -> Unit
) {
    val megaColors = LocalMegaColors.current
    val statusLabel = when (item.status) {
        BatchItemStatus.PENDING -> stringResource(R.string.batch_status_pending)
        BatchItemStatus.VALIDATING -> stringResource(R.string.state_validating)
        BatchItemStatus.ANALYZING -> stringResource(R.string.state_analyzing)
        BatchItemStatus.PREPARING -> stringResource(R.string.state_preparing)
        BatchItemStatus.DOWNLOADING -> stringResource(R.string.state_downloading)
        BatchItemStatus.PROCESSING -> stringResource(R.string.state_processing)
        BatchItemStatus.VERIFYING -> stringResource(R.string.state_verifying)
        BatchItemStatus.COMPLETED -> stringResource(R.string.batch_status_completed)
        BatchItemStatus.FAILED -> item.error?.let { stringResource(it.messageRes) }
            ?: stringResource(R.string.batch_status_failed)
        BatchItemStatus.CANCELLED -> stringResource(R.string.batch_status_cancelled)
    }

    val accentColor = when (item.status) {
        BatchItemStatus.COMPLETED -> megaColors.brandGreen
        BatchItemStatus.FAILED -> MaterialTheme.colorScheme.error
        BatchItemStatus.CANCELLED -> megaColors.sunIcon
        BatchItemStatus.PENDING -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> megaColors.brandGreen
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                when (item.status) {
                    BatchItemStatus.COMPLETED -> Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                    BatchItemStatus.FAILED -> Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                    BatchItemStatus.CANCELLED -> Icon(
                        imageVector = Icons.Rounded.Clear,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    BatchItemStatus.PENDING -> Icon(
                        imageVector = Icons.Rounded.HourglassEmpty,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    else -> CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = accentColor
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.fileName.ifBlank { item.title.ifBlank { item.hostDomain } },
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val speedText = FormatUtils.formatSpeed(item.speedBytesPerSec, speedUnit)
                val etaText = FormatUtils.formatEta(item.etaSeconds)
                val meta = buildString {
                    append(statusLabel)
                    if (speedText.isNotBlank()) {
                        append("  •  ")
                        append(speedText)
                    }
                    if (etaText.isNotBlank()) {
                        append("  •  ETA ")
                        append(etaText)
                    }
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = if (item.status == BatchItemStatus.FAILED) accentColor
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (item.status == BatchItemStatus.FAILED || item.status == BatchItemStatus.CANCELLED) {
                IconButton(onClick = onRetry) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.cd_retry_queue_item),
                        tint = megaColors.brandGreen,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (!item.status.isActive) {
                IconButton(onClick = onRemove) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_remove_queue_item),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (item.status == BatchItemStatus.DOWNLOADING ||
            item.status == BatchItemStatus.PROCESSING ||
            item.status == BatchItemStatus.VERIFYING
        ) {
            if (item.percent in 0..100) {
                LinearProgressIndicator(
                    progress = { (item.percent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape),
                    color = megaColors.brandGreen,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = StrokeCap.Round
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape),
                    color = megaColors.brandGreen,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = StrokeCap.Round
                )
            }
        }
    }
}
