package com.hesam.megadownloader.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.hesam.megadownloader.R
import com.hesam.megadownloader.ui.components.GlassCard
import com.hesam.megadownloader.ui.theme.LocalMegaColors

/**
 * One-time first-launch setup wizard strictly following Sections 2.1 - 2.5:
 * 1. Download Folder Access (SAF ACTION_OPEN_DOCUMENT_TREE)
 * 2. Notification Permission (runtime request on Android 13+)
 * 3. Battery Optimization guidance (optional, safe system intent)
 * 4. User Name (stored locally)
 * 5. Welcome Introduction ("Understood")
 */
@Composable
fun FirstLaunchSetupScreen(
    onSaveFolder: (Uri) -> Boolean,
    onFolderDisplayName: (String) -> String,
    onCompleteSetup: (userName: String, folderUri: String) -> Unit
) {
    val context = LocalContext.current
    val megaColors = LocalMegaColors.current

    var step by rememberSaveable { mutableIntStateOf(0) }
    var selectedFolderUri by rememberSaveable { mutableStateOf("") }
    var folderError by rememberSaveable { mutableStateOf(false) }

    var notificationGranted by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }
    var notificationRequested by rememberSaveable { mutableStateOf(false) }
    var batteryUnavailable by rememberSaveable { mutableStateOf(false) }

    var userName by rememberSaveable { mutableStateOf("") }
    var showNameError by rememberSaveable { mutableStateOf(false) }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            if (onSaveFolder(uri)) {
                selectedFolderUri = uri.toString()
                folderError = false
            } else {
                folderError = true
            }
        }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationGranted = granted
        notificationRequested = true
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = stringResource(R.string.setup_step_indicator, step + 1, 5),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            LinearProgressIndicator(
                progress = { (step + 1) / 5f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape),
                color = megaColors.brandGreen,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeCap = StrokeCap.Round
            )

            Spacer(modifier = Modifier.height(20.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AnimatedContent(
                    targetState = step,
                    transitionSpec = {
                        fadeIn(tween(240)) togetherWith fadeOut(tween(180))
                    },
                    label = "setup_step"
                ) { currentStep ->
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = 22.dp
                    ) {
                        when (currentStep) {
                            0 -> {
                                SetupHeaderIcon(Icons.Rounded.FolderOpen)
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = stringResource(R.string.setup_folder_title),
                                    style = MaterialTheme.typography.headlineSmall,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = stringResource(R.string.setup_folder_desc),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(20.dp))

                                if (selectedFolderUri.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = megaColors.brandGreen.copy(alpha = 0.14f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = null,
                                                tint = megaColors.brandGreen
                                            )
                                            Text(
                                                text = stringResource(
                                                    R.string.setup_folder_selected,
                                                    onFolderDisplayName(selectedFolderUri)
                                                ),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(12.dp))
                                }

                                if (folderError) {
                                    Text(
                                        text = stringResource(R.string.setup_folder_error_restricted),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.error,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 12.dp)
                                    )
                                }

                                Button(
                                    onClick = { folderPickerLauncher.launch(null) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("setup_select_folder_button"),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = megaColors.brandGreen
                                    )
                                ) {
                                    Text(
                                        text = if (selectedFolderUri.isBlank()) {
                                            stringResource(R.string.setup_folder_select_btn)
                                        } else {
                                            stringResource(R.string.setup_folder_change_btn)
                                        },
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }

                            1 -> {
                                SetupHeaderIcon(Icons.Rounded.NotificationsActive)
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = stringResource(R.string.setup_notif_title),
                                    style = MaterialTheme.typography.headlineSmall,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = stringResource(R.string.setup_notif_desc),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(stringResource(R.string.setup_notif_item_progress), style = MaterialTheme.typography.bodyMedium)
                                    Text(stringResource(R.string.setup_notif_item_status), style = MaterialTheme.typography.bodyMedium)
                                    Text(stringResource(R.string.setup_notif_item_done), style = MaterialTheme.typography.bodyMedium)
                                    Text(stringResource(R.string.setup_notif_item_fail), style = MaterialTheme.typography.bodyMedium)
                                }
                                Spacer(modifier = Modifier.height(18.dp))

                                if (notificationGranted) {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = megaColors.brandGreen.copy(alpha = 0.14f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = null,
                                                tint = megaColors.brandGreen
                                            )
                                            Text(
                                                text = stringResource(R.string.setup_notif_granted),
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        }
                                    }
                                } else {
                                    if (notificationRequested) {
                                        Text(
                                            text = stringResource(R.string.setup_notif_denied_note),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.padding(bottom = 12.dp)
                                        )
                                    }
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        Button(
                                            onClick = {
                                                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(52.dp)
                                                .testTag("setup_allow_notifications_button"),
                                            shape = RoundedCornerShape(16.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = megaColors.brandGreen
                                            )
                                        ) {
                                            Text(stringResource(R.string.setup_notif_allow_btn))
                                        }
                                    }
                                }
                            }

                            2 -> {
                                SetupHeaderIcon(Icons.Rounded.BatteryChargingFull)
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = stringResource(R.string.setup_battery_title),
                                    style = MaterialTheme.typography.headlineSmall,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = stringResource(R.string.setup_battery_desc),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(18.dp))

                                if (batteryUnavailable) {
                                    Text(
                                        text = stringResource(R.string.setup_battery_unavailable),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(bottom = 12.dp)
                                    )
                                }

                                OutlinedButton(
                                    onClick = {
                                        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                        val opened = runCatching {
                                            context.startActivity(intent)
                                            true
                                        }.getOrElse {
                                            val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                data = Uri.fromParts("package", context.packageName, null)
                                            }
                                            runCatching {
                                                context.startActivity(fallback)
                                                true
                                            }.getOrDefault(false)
                                        }
                                        if (!opened) batteryUnavailable = true
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("setup_battery_button"),
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    Text(stringResource(R.string.setup_battery_open_btn))
                                }
                            }

                            3 -> {
                                SetupHeaderIcon(Icons.Rounded.Person)
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = stringResource(R.string.setup_name_title),
                                    style = MaterialTheme.typography.headlineSmall,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = stringResource(R.string.setup_name_desc),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(18.dp))
                                OutlinedTextField(
                                    value = userName,
                                    onValueChange = {
                                        userName = it
                                        if (showNameError && it.isNotBlank()) showNameError = false
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("setup_name_input"),
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    placeholder = { Text(stringResource(R.string.setup_name_hint)) },
                                    isError = showNameError,
                                    supportingText = if (showNameError) {
                                        { Text(stringResource(R.string.setup_name_error)) }
                                    } else null
                                )
                            }

                            else -> {
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.ic_app_logo_art),
                                        contentDescription = stringResource(R.string.cd_app_logo),
                                        modifier = Modifier
                                            .size(84.dp)
                                            .clip(RoundedCornerShape(24.dp)),
                                        contentScale = ContentScale.Crop
                                    )
                                }
                                Spacer(modifier = Modifier.height(16.dp))
                                val displayName = userName.trim().ifBlank { "دوست عزیز" }
                                Text(
                                    text = stringResource(R.string.setup_welcome_title, displayName),
                                    style = MaterialTheme.typography.headlineSmall,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = stringResource(R.string.setup_welcome_intro),
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(stringResource(R.string.setup_welcome_point_1), style = MaterialTheme.typography.bodyMedium)
                                    Text(stringResource(R.string.setup_welcome_point_2), style = MaterialTheme.typography.bodyMedium)
                                    Text(stringResource(R.string.setup_welcome_point_3), style = MaterialTheme.typography.bodyMedium)
                                    Text(stringResource(R.string.setup_welcome_point_4), style = MaterialTheme.typography.bodyMedium)
                                    Text(stringResource(R.string.setup_welcome_point_5), style = MaterialTheme.typography.bodyMedium)
                                    Text(stringResource(R.string.setup_welcome_point_6), style = MaterialTheme.typography.bodyMedium)
                                    Text(stringResource(R.string.setup_welcome_point_7), style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (step > 0) {
                    TextButton(
                        onClick = { step -= 1 },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text(stringResource(R.string.setup_prev_btn))
                    }
                } else {
                    Spacer(modifier = Modifier.size(48.dp))
                }

                when (step) {
                    0 -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (selectedFolderUri.isBlank()) {
                                TextButton(
                                    onClick = { step = 1 },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text(stringResource(R.string.setup_skip_btn))
                                }
                            }
                            Button(
                                onClick = { step = 1 },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("setup_next_button"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = megaColors.brandGreen)
                            ) {
                                Text(stringResource(R.string.setup_next_btn))
                            }
                        }
                    }
                    3 -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (userName.trim().isEmpty()) {
                                TextButton(
                                    onClick = {
                                        showNameError = false
                                        step = 4
                                    },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text(stringResource(R.string.setup_skip_btn))
                                }
                            }
                            Button(
                                onClick = {
                                    showNameError = false
                                    step = 4
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("setup_next_button"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = megaColors.brandGreen)
                            ) {
                                Text(stringResource(R.string.setup_next_btn))
                            }
                        }
                    }
                    4 -> {
                        Button(
                            onClick = { onCompleteSetup(userName, selectedFolderUri) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("setup_understood_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = megaColors.brandGreen)
                        ) {
                            Text(stringResource(R.string.setup_understood_btn))
                        }
                    }
                    else -> {
                        Button(
                            onClick = { step += 1 },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("setup_next_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = megaColors.brandGreen)
                        ) {
                            Text(stringResource(R.string.setup_next_btn))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupHeaderIcon(icon: ImageVector) {
    val megaColors = LocalMegaColors.current
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(megaColors.brandGreen.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = megaColors.brandGreen,
                modifier = Modifier.size(32.dp)
            )
        }
    }
}
