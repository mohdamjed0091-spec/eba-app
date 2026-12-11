package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import com.example.BuildConfig
import com.example.R
import com.example.data.InAppUpdateState
import com.example.data.LogoImageCodec
import com.example.data.ShopSettings
import com.example.ui.components.CroppedShopLogo
import com.example.ui.components.ScreenListPadding
import com.example.ui.components.ShopInputField
import com.example.ui.components.startInAppApkUpdate
import com.example.ui.components.staffBadgeColors
import com.example.ui.theme.MonoSmallStyle
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun ShopSettingsScreen(
    settings: ShopSettings,
    activeSalesman: String,
    userEmail: String?,
    showSavedBadge: Boolean,
    isSubmitting: Boolean,
    onBack: () -> Unit,
    onSwitchSalesmanClick: () -> Unit,
    onPhotoError: (String) -> Unit,
    onSave: (
        displayName: String,
        logoShape: String,
        logoZoom: Double,
        logoPanX: Double,
        logoPanY: Double,
        logoBase64: String
    ) -> Unit,
    onSaveUpdateConfig: (
        latestVersionCode: Long,
        latestVersionName: String,
        updateDownloadUrl: String,
        updateNotes: String
    ) -> Unit,
    onResetAllData: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var displayName by remember(settings.displayName) { mutableStateOf(settings.displayName) }
    var logoShape by remember(settings.logoShape) { mutableStateOf(settings.logoShape) }
    var logoZoom by remember(settings.logoZoom) { mutableFloatStateOf(settings.logoZoom.toFloat()) }
    var logoPanX by remember(settings.logoPanX) { mutableFloatStateOf(settings.logoPanX.toFloat()) }
    var logoPanY by remember(settings.logoPanY) { mutableFloatStateOf(settings.logoPanY.toFloat()) }
    var logoBase64 by remember(settings.logoBase64) { mutableStateOf(settings.logoBase64) }
    var updateUrlInput by remember(settings.updateDownloadUrl) { mutableStateOf(settings.updateDownloadUrl) }
    var updateVersionNameInput by remember(settings.latestVersionName) { mutableStateOf(settings.latestVersionName) }
    var updateVersionCodeInput by remember(settings.latestVersionCode) {
        mutableStateOf(if (settings.latestVersionCode > 0L) settings.latestVersionCode.toString() else "")
    }
    var updateNotesInput by remember(settings.updateNotes) { mutableStateOf(settings.updateNotes) }
    var updateUrlError by remember { mutableStateOf(false) }
    var inAppUpdateState by remember(settings.updateFingerprint) {
        mutableStateOf<InAppUpdateState>(InAppUpdateState.Idle)
    }
    var isProcessingPhoto by remember { mutableStateOf(false) }
    var hasNewlyLoadedLogo by remember { mutableStateOf(false) }
    var showResetConfirmDialog by remember { mutableStateOf(false) }

    val handlePickedUri: (android.net.Uri?) -> Unit = { uri ->
        if (uri != null) {
            scope.launch {
                isProcessingPhoto = true
                val encodedResult = LogoImageCodec.encodeUriToBase64(context, uri)
                isProcessingPhoto = false
                encodedResult.onSuccess { encoded ->
                    logoBase64 = encoded
                    logoZoom = 1.0f
                    logoPanX = 0f
                    logoPanY = 0f
                    hasNewlyLoadedLogo = true
                }.onFailure { err ->
                    onPhotoError(err.localizedMessage ?: "Could not load selected logo image")
                }
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = handlePickedUri
    )

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
        onResult = handlePickedUri
    )

    val previewSettings = remember(settings, displayName, logoShape, logoZoom, logoPanX, logoPanY, logoBase64) {
        settings.copy(
            displayName = displayName,
            logoShape = logoShape,
            logoZoom = logoZoom.toDouble(),
            logoPanX = logoPanX.toDouble(),
            logoPanY = logoPanY.toDouble(),
            logoBase64 = logoBase64
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Contextual Header with Back Button
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                .clickable(onClick = onBack)
                                .testTag("settings_back_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.settings_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.subtitle_settings),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = showSavedBadge,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ) {
                            Text(
                                text = stringResource(R.string.settings_saved),
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
            }
        }

        LazyColumn(
            contentPadding = ScreenListPadding,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .weight(1f)
        ) {
            // Interactive Logo Upload, Resize & Crop Card
            item(key = "logo_crop_card") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.settings_logo_section),
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.settings_reset),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        logoZoom = 1.0f
                                        logoPanX = 0f
                                        logoPanY = 0f
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .testTag("reset_logo_button")
                            )
                        }

                        // Crop Preview Frame (Exact match to Opening Splash & Header)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 16.dp, horizontal = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CroppedShopLogo(
                                    settings = previewSettings,
                                    size = 144.dp,
                                    borderColor = MaterialTheme.colorScheme.primary,
                                    borderWidth = 2.dp,
                                    modifier = Modifier.testTag("logo_crop_preview")
                                )

                                Text(
                                    text = when {
                                        isProcessingPhoto -> stringResource(R.string.settings_loading_logo)
                                        hasNewlyLoadedLogo -> stringResource(R.string.settings_logo_ready_hint)
                                        else -> stringResource(R.string.settings_adjust_hint)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (hasNewlyLoadedLogo) {
                                        MaterialTheme.colorScheme.secondary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    textAlign = TextAlign.Center
                                )

                                OutlinedButton(
                                    onClick = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(
                                                ActivityResultContracts.PickVisualMedia.ImageOnly
                                            )
                                        )
                                    },
                                    enabled = !isProcessingPhoto && !isSubmitting,
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                                    modifier = Modifier.testTag("pick_logo_image_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AddPhotoAlternate,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.settings_choose_logo_photo),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_browse_logo_files),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable(enabled = !isProcessingPhoto && !isSubmitting) {
                                                filePickerLauncher.launch("image/*")
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                            .testTag("browse_logo_files_button")
                                    )

                                    if (logoBase64.isNotBlank()) {
                                        Text(
                                            text = stringResource(R.string.settings_use_default_logo),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable {
                                                    logoBase64 = ""
                                                    logoZoom = 1.0f
                                                    logoPanX = 0f
                                                    logoPanY = 0f
                                                    hasNewlyLoadedLogo = false
                                                }
                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                                .testTag("use_default_logo_button")
                                        )
                                    }
                                }
                            }
                        }

                        // Crop Shape Toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.settings_crop_shape),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier.padding(4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    listOf(
                                        "circle" to stringResource(R.string.settings_shape_circle),
                                        "square" to stringResource(R.string.settings_shape_square)
                                    ).forEach { (shapeKey, label) ->
                                        val selected = logoShape == shapeKey
                                        Surface(
                                            shape = CircleShape,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.surfaceContainerLowest
                                            } else Color.Transparent,
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable { logoShape = shapeKey }
                                                .testTag("shape_${shapeKey}_button")
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (selected) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Logo Zoom Slider
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_logo_zoom),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = String.format(Locale.US, "%.2f×", logoZoom),
                                    style = MonoSmallStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Slider(
                                value = logoZoom,
                                onValueChange = { logoZoom = it },
                                valueRange = 0.8f..2.2f,
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier.testTag("logo_zoom_slider")
                            )
                        }

                        // Horizontal & Vertical Pan Sliders
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_pan_x),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Slider(
                                    value = logoPanX,
                                    onValueChange = { logoPanX = it },
                                    valueRange = -30f..30f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = MaterialTheme.colorScheme.primary,
                                        activeTrackColor = MaterialTheme.colorScheme.primary
                                    ),
                                    modifier = Modifier.testTag("logo_pan_x_slider")
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_pan_y),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Slider(
                                    value = logoPanY,
                                    onValueChange = { logoPanY = it },
                                    valueRange = -30f..30f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = MaterialTheme.colorScheme.primary,
                                        activeTrackColor = MaterialTheme.colorScheme.primary
                                    ),
                                    modifier = Modifier.testTag("logo_pan_y_slider")
                                )
                            }
                        }

                        Text(
                            text = stringResource(R.string.settings_logo_everywhere_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Button(
                            onClick = {
                                hasNewlyLoadedLogo = false
                                onSave(
                                    displayName,
                                    logoShape,
                                    logoZoom.toDouble(),
                                    logoPanX.toDouble(),
                                    logoPanY.toDouble(),
                                    logoBase64
                                )
                            },
                            enabled = !isSubmitting && !isProcessingPhoto,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("save_logo_settings_button")
                        ) {
                            Text(
                                text = stringResource(R.string.settings_save_logo),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }

            // Counter Staff on This Phone Card
            item(key = "staff_phone_card") {
                val (badgeBg, badgeFg) = staffBadgeColors(activeSalesman)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(badgeBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Person,
                                    contentDescription = null,
                                    tint = badgeFg,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = stringResource(R.string.settings_staff_section),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = activeSalesman.ifBlank { stringResource(R.string.staff_select_prompt) },
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = onSwitchSalesmanClick,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.testTag("settings_switch_staff_button")
                        ) {
                            Text(
                                text = stringResource(R.string.settings_staff_change),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }

            // App Updates (All Staff Phones) Card
            item(key = "app_updates_card") {
                val isBannerLive = settings.hasValidUpdateLink
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.SystemUpdate,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = stringResource(R.string.settings_update_section),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Surface(
                                shape = CircleShape,
                                color = if (isBannerLive) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                }
                            ) {
                                Text(
                                    text = if (isBannerLive) {
                                        stringResource(R.string.settings_update_status_live)
                                    } else {
                                        stringResource(R.string.settings_update_status_none)
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (isBannerLive) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.settings_update_installed,
                                    BuildConfig.VERSION_NAME,
                                    BuildConfig.VERSION_CODE
                                ),
                                style = MonoSmallStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }

                        Text(
                            text = stringResource(R.string.settings_update_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        ShopInputField(
                            label = stringResource(R.string.settings_update_url_label),
                            value = updateUrlInput,
                            onValueChange = {
                                updateUrlInput = it
                                updateUrlError = false
                            },
                            placeholder = stringResource(R.string.settings_update_url_placeholder),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            testTag = "update_download_url_input"
                        )

                        if (updateUrlError) {
                            Text(
                                text = stringResource(R.string.settings_update_url_error),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ShopInputField(
                                label = stringResource(R.string.settings_update_version_label),
                                value = updateVersionNameInput,
                                onValueChange = { updateVersionNameInput = it.take(40) },
                                placeholder = stringResource(R.string.settings_update_version_placeholder),
                                testTag = "update_version_name_input",
                                modifier = Modifier.weight(1f)
                            )
                            ShopInputField(
                                label = stringResource(R.string.settings_update_build_label),
                                value = updateVersionCodeInput,
                                onValueChange = { raw ->
                                    updateVersionCodeInput = raw.filter { it.isDigit() }.take(6)
                                },
                                placeholder = stringResource(R.string.settings_update_build_placeholder),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                testTag = "update_version_code_input",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        ShopInputField(
                            label = stringResource(R.string.settings_update_notes_label),
                            value = updateNotesInput,
                            onValueChange = { updateNotesInput = it.take(240) },
                            placeholder = stringResource(R.string.settings_update_notes_placeholder),
                            testTag = "update_notes_input"
                        )

                        Button(
                            onClick = {
                                val trimmedUrl = updateUrlInput.trim()
                                if (trimmedUrl.isNotEmpty() && !trimmedUrl.startsWith("https://")) {
                                    updateUrlError = true
                                    return@Button
                                }
                                updateUrlError = false
                                val parsedBuild = updateVersionCodeInput.trim().toLongOrNull() ?: 0L
                                onSaveUpdateConfig(
                                    parsedBuild,
                                    updateVersionNameInput.trim(),
                                    trimmedUrl,
                                    updateNotesInput.trim()
                                )
                            },
                            enabled = !isSubmitting,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("publish_update_banner_button")
                        ) {
                            Text(
                                text = stringResource(R.string.settings_update_publish_btn),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (isBannerLive) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                val isDownloadingUpdate = inAppUpdateState is InAppUpdateState.Downloading
                                val downloadBtnLabel = when (val state = inAppUpdateState) {
                                    is InAppUpdateState.Downloading -> {
                                        val pct = state.progressPercent
                                        if (pct != null) {
                                            stringResource(R.string.update_banner_downloading_percent, pct)
                                        } else {
                                            stringResource(R.string.update_banner_downloading)
                                        }
                                    }
                                    is InAppUpdateState.ReadyToInstall -> stringResource(R.string.update_banner_btn_install)
                                    else -> stringResource(R.string.settings_update_open_btn)
                                }
                                OutlinedButton(
                                    onClick = {
                                        startInAppApkUpdate(
                                            context = context,
                                            scope = scope,
                                            rawUrl = settings.cleanUpdateUrl,
                                            currentState = inAppUpdateState,
                                            onStateChange = { inAppUpdateState = it },
                                            onError = onPhotoError
                                        )
                                    },
                                    enabled = !isDownloadingUpdate,
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("test_update_link_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.OpenInBrowser,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = downloadBtnLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                OutlinedButton(
                                    onClick = {
                                        updateUrlInput = ""
                                        updateVersionNameInput = ""
                                        updateVersionCodeInput = ""
                                        updateNotesInput = ""
                                        updateUrlError = false
                                        onSaveUpdateConfig(0L, "", "", "")
                                    },
                                    enabled = !isSubmitting,
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("clear_update_banner_button")
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_update_clear_btn),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Store Name & Wordmark Card
            item(key = "store_identity_card") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_identity_section),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.ic_eba_launcher),
                                    contentDescription = stringResource(R.string.cd_shop_wordmark),
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .height(64.dp)
                                        .fillMaxWidth()
                                )
                            }
                        }

                        ShopInputField(
                            label = stringResource(R.string.settings_display_name),
                            value = displayName,
                            onValueChange = { displayName = it },
                            testTag = "shop_display_name_input"
                        )
                    }
                }
            }

            // Reset Shop Data Card (clears all amounts/entries to ₹0 while preserving logo)
            item(key = "reset_data_card") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_reset_data_title),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.settings_reset_data_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = { showResetConfirmDialog = true },
                            enabled = !isSubmitting,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("reset_all_data_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteSweep,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.settings_reset_data_btn),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }

            // Account & Sign Out Card
            item(key = "account_card") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_account_section),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (!userEmail.isNullOrBlank()) {
                            Text(
                                text = userEmail,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = onSignOut,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Logout,
                                contentDescription = stringResource(R.string.cd_sign_out),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.settings_sign_out),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    }

    if (showResetConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showResetConfirmDialog = false },
            title = { Text(stringResource(R.string.settings_reset_dialog_title)) },
            text = { Text(stringResource(R.string.settings_reset_dialog_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetConfirmDialog = false
                        onResetAllData()
                    },
                    modifier = Modifier.testTag("confirm_reset_all_data_button")
                ) {
                    Text(
                        text = stringResource(R.string.settings_reset_dialog_confirm),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirmDialog = false }) {
                    Text(stringResource(R.string.cancel_action))
                }
            }
        )
    }
}
