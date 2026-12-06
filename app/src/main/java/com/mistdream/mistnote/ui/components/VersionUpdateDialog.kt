package com.mistdream.mistnote.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mistdream.mistnote.data.ReleaseInfo

/**
 * Reusable MD3 dialog presenting a newer GitHub Release with release notes,
 * direct download / release page actions, and an optional "之后不再提示" toggle.
 */
@Composable
fun VersionUpdateDialog(
    release: ReleaseInfo,
    currentVersion: String,
    showDontPromptAgainOption: Boolean,
    onDismiss: (suppressFuturePrompts: Boolean) -> Unit,
    onOpenUrl: (String) -> Unit
) {
    var dontRemindAgain by remember(release.tagName) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { onDismiss(dontRemindAgain) },
        title = { Text("发现新版本 ${release.tagName}") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "当前版本：v$currentVersion → 最新版本：${release.tagName}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                if (release.title.isNotBlank() && release.title != release.tagName) {
                    Text(
                        text = release.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (release.releaseNotes.isNotBlank()) {
                        Text(
                            text = release.releaseNotes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "点击下方按钮前往 GitHub Release 页面下载更新安装包。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (showDontPromptAgainOption) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { dontRemindAgain = !dontRemindAgain }
                    ) {
                        Checkbox(
                            checked = dontRemindAgain,
                            onCheckedChange = { dontRemindAgain = it }
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "之后不再提示",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val targetUrl = release.apkDownloadUrl ?: release.htmlUrl
                onDismiss(dontRemindAgain)
                onOpenUrl(targetUrl)
            }) {
                Text("前往下载更新")
            }
        },
        dismissButton = {
            Row {
                if (release.apkDownloadUrl != null) {
                    TextButton(onClick = {
                        val pageUrl = release.htmlUrl
                        onDismiss(dontRemindAgain)
                        onOpenUrl(pageUrl)
                    }) {
                        Text("发布详情")
                    }
                }
                TextButton(onClick = { onDismiss(dontRemindAgain) }) {
                    Text(if (dontRemindAgain) "关闭" else "稍后")
                }
            }
        }
    )
}
