package com.ningyvu.mteam.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ningyvu.mteam.BuildConfig
import com.ningyvu.mteam.ui.theme.MTeamColors
import com.ningyvu.mteam.util.Formatters

@Composable
fun UpdateDialog(
    state: UpdateUiState,
    onStartUpdate: () -> Unit,
    onRetryInstall: () -> Unit,
    onOpenPermissionSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val release = state.availableRelease ?: return
    if (!state.showDialog) return
    val uriHandler = LocalUriHandler.current

    AlertDialog(
        onDismissRequest = {
            if (!state.isDownloading) onDismiss()
        },
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "发现新版本 ${release.tagName}",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
                if (release.isPrerelease) {
                    BadgePill(
                        text = "Pre-release",
                        backgroundColor = MTeamColors.PromoAmber,
                        textColor = Color.White,
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "当前版本 v${BuildConfig.VERSION_NAME} → ${release.tagName}（${Formatters.formatBytes(release.apkSizeBytes)}）",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (release.releaseNotes.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp),
                    ) {
                        Text(
                            text = release.releaseNotes,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(10.dp),
                        )
                    }
                }

                if (state.isDownloading) {
                    Spacer(modifier = Modifier.height(2.dp))
                    val progress = state.downloadProgress
                    if (progress != null) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = "正在下载：${Formatters.formatBytes(state.downloadedBytes)} / ${Formatters.formatBytes(state.totalBytes)} (${(progress * 100).toInt()}%)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(
                            text = "正在下载：${Formatters.formatBytes(state.downloadedBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                state.dialogError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                if (state.needsInstallPermission) {
                    TextButton(onClick = onOpenPermissionSettings) {
                        Text("前往设置授予安装权限")
                    }
                }

                if (release.htmlUrl.isNotBlank() && !state.isDownloading) {
                    TextButton(
                        onClick = {
                            runCatching { uriHandler.openUri(release.htmlUrl) }
                        },
                    ) {
                        Text("在浏览器查看 Release")
                    }
                }
            }
        },
        confirmButton = {
            when {
                state.isDownloading -> {
                    TextButton(onClick = onDismiss) { Text("取消下载") }
                }
                state.downloadedApkFile != null -> {
                    Button(onClick = onRetryInstall) { Text("立即安装") }
                }
                else -> {
                    Button(onClick = onStartUpdate) { Text("立即更新") }
                }
            }
        },
        dismissButton = {
            if (!state.isDownloading) {
                TextButton(onClick = onDismiss) { Text("稍后") }
            }
        },
    )
}
