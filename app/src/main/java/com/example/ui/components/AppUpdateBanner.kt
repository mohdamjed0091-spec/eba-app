package com.example.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.InAppUpdateState
import com.example.data.InAppUpdater
import com.example.data.NonApkResponseException
import com.example.data.ShopSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Opens an HTTPS app update download URL (e.g., Google Drive or Firebase App Distribution)
 * in the device's default browser using a standard ACTION_VIEW intent.
 * Uses zero restricted permissions and complies fully with Google Play policies.
 */
fun openUpdateUrlInBrowser(
    context: Context,
    rawUrl: String,
    onError: (String) -> Unit
) {
    val cleanUrl = rawUrl.trim()
    if (!cleanUrl.startsWith("https://") || cleanUrl.length <= 8) {
        onError(context.getString(R.string.settings_update_url_error))
        return
    }
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(cleanUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        onError(context.getString(R.string.update_open_browser_error))
    } catch (_: Exception) {
        onError(context.getString(R.string.update_open_browser_error))
    }
}

/**
 * Downloads the APK directly inside the app and launches Android's package installer.
 * If the URL serves an HTML page (e.g., a Drive preview/confirmation page) instead of a
 * direct APK binary, it automatically falls back to opening the URL in the browser.
 */
fun startInAppApkUpdate(
    context: Context,
    scope: CoroutineScope,
    rawUrl: String,
    currentState: InAppUpdateState,
    onStateChange: (InAppUpdateState) -> Unit,
    onError: (String) -> Unit
) {
    if (currentState is InAppUpdateState.Downloading) return
    if (currentState is InAppUpdateState.ReadyToInstall) {
        val cachedApk = InAppUpdater.getCachedApkFile(context)
        if (cachedApk.exists()) {
            InAppUpdater.launchApkInstaller(context, cachedApk, onError)
            return
        }
    }

    scope.launch {
        onStateChange(InAppUpdateState.Downloading(progressPercent = null))
        val result = InAppUpdater.downloadApk(
            context = context,
            rawUrl = rawUrl,
            onProgress = { pct ->
                onStateChange(InAppUpdateState.Downloading(progressPercent = pct))
            }
        )
        result.fold(
            onSuccess = { apkFile ->
                onStateChange(InAppUpdateState.ReadyToInstall)
                InAppUpdater.launchApkInstaller(context, apkFile, onError)
            },
            onFailure = { err ->
                if (err is NonApkResponseException) {
                    onStateChange(InAppUpdateState.Idle)
                    openUpdateUrlInBrowser(context = context, rawUrl = rawUrl, onError = onError)
                } else {
                    val msg = err.localizedMessage ?: context.getString(R.string.update_download_failed_generic)
                    onStateChange(InAppUpdateState.Error(msg))
                    onError(msg)
                }
            }
        )
    }
}

@Composable
fun AppUpdateBanner(
    visible: Boolean,
    settings: ShopSettings,
    onUpdateClick: () -> Unit,
    onDismissClick: () -> Unit,
    modifier: Modifier = Modifier,
    updateState: InAppUpdateState = InAppUpdateState.Idle
) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier
    ) {
        val versionLabel = settings.latestVersionName.trim()
        val titleText = if (versionLabel.isNotEmpty()) {
            stringResource(R.string.update_banner_title_version, versionLabel)
        } else {
            stringResource(R.string.update_banner_title)
        }
        val noteText = when (updateState) {
            is InAppUpdateState.ReadyToInstall -> stringResource(R.string.update_banner_ready_note)
            else -> settings.updateNotes.trim().ifEmpty {
                stringResource(R.string.update_banner_default_note)
            }
        }
        val isDownloading = updateState is InAppUpdateState.Downloading
        val buttonLabel = when (updateState) {
            is InAppUpdateState.Downloading -> {
                val pct = updateState.progressPercent
                if (pct != null) {
                    stringResource(R.string.update_banner_downloading_percent, pct)
                } else {
                    stringResource(R.string.update_banner_downloading)
                }
            }
            is InAppUpdateState.ReadyToInstall -> stringResource(R.string.update_banner_btn_install)
            else -> stringResource(R.string.update_banner_btn)
        }

        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("app_update_banner")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SystemUpdate,
                            contentDescription = stringResource(R.string.cd_update_available_icon),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Text(
                            text = titleText,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = noteText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        onClick = onUpdateClick,
                        enabled = !isDownloading,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .height(36.dp)
                            .testTag("app_update_banner_action_button")
                    ) {
                        Text(
                            text = buttonLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onDismissClick)
                            .testTag("app_update_banner_dismiss_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cd_dismiss_update_banner),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (updateState is InAppUpdateState.Downloading) {
                    val pct = updateState.progressPercent
                    if (pct != null) {
                        LinearProgressIndicator(
                            progress = { (pct / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(3.dp)
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(3.dp)
                        )
                    }
                }
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                    thickness = 1.dp
                )
            }
        }
    }
}
