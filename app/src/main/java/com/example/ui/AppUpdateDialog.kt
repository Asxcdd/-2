package com.example.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.SecurityUpdate
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.DataFormatter
import com.example.updater.AppUpdateManager
import com.example.updater.UpdateDialogState
import com.example.updater.canDismissUpdateState

@Composable
fun AppUpdateDialog(
    state: UpdateDialogState,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit = {},
    onRelaunchInstaller: () -> Unit = {},
    onDismiss: () -> Unit
) {
    if (state is UpdateDialogState.Hidden) return

    val context = LocalContext.current
    val info = when (state) {
        is UpdateDialogState.Available -> state.info
        is UpdateDialogState.Downloading -> state.info
        is UpdateDialogState.NeedsInstallPermission -> state.info
        is UpdateDialogState.InstallerLaunched -> state.info
        is UpdateDialogState.Error -> state.info
        UpdateDialogState.Hidden -> return
    }

    val canDismiss = canDismissUpdateState(state)
    var externalBrowserError by remember(state) { mutableStateOf(false) }

    val openBrowserFallback = {
        val opened = AppUpdateManager.openExternalDownloadUrl(context, info.apkUrl)
        externalBrowserError = !opened
    }

    AlertDialog(
        onDismissRequest = {
            if (canDismiss) onDismiss()
        },
        properties = DialogProperties(
            dismissOnBackPress = canDismiss,
            dismissOnClickOutside = canDismiss
        ),
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        icon = {
            val isError = state is UpdateDialogState.Error
            val tint = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = tint.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, tint.copy(alpha = 0.35f)),
                modifier = Modifier.size(54.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = when (state) {
                            is UpdateDialogState.NeedsInstallPermission -> Icons.Rounded.SecurityUpdate
                            is UpdateDialogState.InstallerLaunched -> Icons.Rounded.InstallMobile
                            is UpdateDialogState.Error -> Icons.Rounded.ErrorOutline
                            else -> Icons.Rounded.SystemUpdate
                        },
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        },
        title = {
            Text(
                text = "تحديث جديد متوفر (${info.versionName})",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "ما الجديد في الإصدار ${info.versionName}:",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (info.apkSizeMb > 0.0) {
                                Text(
                                    text = DataFormatter.formatMbDouble(info.apkSizeMb),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Text(
                            text = info.releaseNotes,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (info.forceUpdate) {
                            Text(
                                text = "هذا التحديث إلزامي لمواصلة استخدام التطبيق.",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                when (state) {
                    is UpdateDialogState.Downloading -> {
                        val progressValue = state.progress
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (progressValue != null) {
                                LinearProgressIndicator(
                                    progress = { progressValue },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(50))
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(50))
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (state.totalBytes > 0L) {
                                        "${DataFormatter.formatBytes(state.bytesDownloaded)} / ${DataFormatter.formatBytes(state.totalBytes)}"
                                    } else {
                                        "تم تنزيل ${DataFormatter.formatBytes(state.bytesDownloaded)}"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (progressValue != null) {
                                    Text(
                                        text = "${(progressValue * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    is UpdateDialogState.NeedsInstallPermission -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "تم تنزيل التحديث بنجاح! يرجى تفعيل خيار \"السماح من هذا المصدر\" لتثبيت الإصدار الجديد من جيجاتك.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    is UpdateDialogState.InstallerLaunched -> {
                        val isInterrupted = !state.statusMessage.isNullOrBlank()
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isInterrupted) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = state.statusMessage
                                    ?: "تم فتح مثبت النظام لتثبيت التحديث. إذا لم يبدأ التثبيت أو تعذر إكماله، يمكنك إعادة المحاولة أو التنزيل عبر المتصفح أو الإغلاق.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isInterrupted) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                },
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    is UpdateDialogState.Error -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    else -> Unit
                }

                if (state !is UpdateDialogState.Downloading) {
                    OutlinedButton(
                        onClick = openBrowserFallback,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("external_download_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("تنزيل عبر المتصفح", fontWeight = FontWeight.SemiBold)
                    }
                    if (externalBrowserError) {
                        Text(
                            text = "تعذر فتح رابط التحديث في المتصفح. يرجى التحقق من الرابط أو المحاولة لاحقاً.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        confirmButton = {
            when (state) {
                is UpdateDialogState.Available -> {
                    Button(
                        onClick = onStartDownload,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("update_now_button")
                    ) {
                        Text("تحديث الآن", fontWeight = FontWeight.Bold)
                    }
                }

                is UpdateDialogState.Error -> {
                    Button(
                        onClick = onStartDownload,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("retry_update_button")
                    ) {
                        Text("إعادة المحاولة", fontWeight = FontWeight.Bold)
                    }
                }

                is UpdateDialogState.InstallerLaunched -> {
                    Button(
                        onClick = onRelaunchInstaller,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("relaunch_installer_button")
                    ) {
                        Text("إعادة التثبيت", fontWeight = FontWeight.Bold)
                    }
                }

                is UpdateDialogState.NeedsInstallPermission -> {
                    Button(
                        onClick = {
                            if (AppUpdateManager.canInstallPackages(context)) {
                                onRelaunchInstaller()
                            } else {
                                context.startActivity(
                                    AppUpdateManager.createUnknownSourcesSettingsIntent(context)
                                )
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("grant_install_permission_button")
                    ) {
                        Text("السماح بالتثبيت", fontWeight = FontWeight.Bold)
                    }
                }

                is UpdateDialogState.Downloading -> {
                    Spacer(modifier = Modifier.size(1.dp))
                }

                UpdateDialogState.Hidden -> Unit
            }
        },
        dismissButton = {
            when (state) {
                is UpdateDialogState.Downloading -> {
                    TextButton(
                        onClick = onCancelDownload,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("cancel_download_button")
                    ) {
                        Text("إلغاء التنزيل")
                    }
                }

                is UpdateDialogState.Available -> {
                    if (canDismiss) {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("update_later_button")
                        ) {
                            Text("لاحقاً")
                        }
                    }
                }

                is UpdateDialogState.Error,
                is UpdateDialogState.NeedsInstallPermission,
                is UpdateDialogState.InstallerLaunched -> {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("dismiss_update_error_button")
                    ) {
                        Text("إغلاق")
                    }
                }

                UpdateDialogState.Hidden -> Unit
            }
        }
    )
}
