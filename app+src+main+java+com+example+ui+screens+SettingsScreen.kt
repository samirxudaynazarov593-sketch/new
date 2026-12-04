package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.SpeechLanguage
import com.example.data.VoicePilotSettings
import com.example.ui.PermissionSnapshot

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: VoicePilotSettings,
    permissions: PermissionSnapshot,
    isBackgroundServiceRunning: Boolean,
    interactiveNodeCount: Int,
    onRequestMicPermission: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onSelectLanguage: (SpeechLanguage) -> Unit,
    onToggleTts: (Boolean) -> Unit,
    onToggleAutoAiRouting: (Boolean) -> Unit,
    onToggleContinuousListening: (Boolean) -> Unit,
    onToggleNumbersOverlay: (Boolean) -> Unit,
    onToggleBackgroundService: (Boolean) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 760.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "permissions_section") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_permissions_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    PermissionRow(
                        icon = Icons.Rounded.Mic,
                        title = "Mikrofon ruxsati (RECORD_AUDIO)",
                        subtitle = if (permissions.hasMicPermission) {
                            "Faol — ovozli buyruqlar va savollar ishlaydi"
                        } else {
                            "Ovozni eshitish uchun mikrofon ruxsatini bering"
                        },
                        isGranted = permissions.hasMicPermission,
                        actionLabel = if (permissions.hasMicPermission) "Berilgan" else "Ruxsat berish",
                        onAction = onRequestMicPermission,
                        actionEnabled = !permissions.hasMicPermission,
                        testTag = "grant_mic_button"
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    PermissionRow(
                        icon = Icons.Rounded.AccessibilityNew,
                        title = "Maxsus imkoniyatlar (Voice Access)",
                        subtitle = if (permissions.isAccessibilityEnabled) {
                            "Faol ($interactiveNodeCount ta ekran elementi aniqlandi)"
                        } else {
                            "Orqaga, aylantirish, raqam bosish va boshqa ilovalarni boshqarish uchun yoqing"
                        },
                        isGranted = permissions.isAccessibilityEnabled,
                        actionLabel = if (permissions.isAccessibilityEnabled) "Sozlamalar" else "Yoqish",
                        onAction = onOpenAccessibilitySettings,
                        actionEnabled = true,
                        testTag = "open_accessibility_button"
                    )

                    if (!permissions.isAccessibilityEnabled) {
                        Text(
                            text = "Yo‘riqnoma: «Yoqish» tugmasini bosing → Yuklab olingan ilovalar → VoicePilot Ovozli Boshqaruv → Yoqish.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    SwitchRow(
                        icon = Icons.Rounded.NotificationsActive,
                        title = stringResource(R.string.settings_background_service_title),
                        subtitle = if (isBackgroundServiceRunning) {
                            "Fon xizmati faol (bildirishnoma panelida ko‘rinadi)"
                        } else {
                            stringResource(R.string.settings_background_service_desc)
                        },
                        checked = isBackgroundServiceRunning || settings.backgroundServiceEnabled,
                        onCheckedChange = onToggleBackgroundService,
                        testTag = "background_service_switch"
                    )
                }
            }
        }

        item(key = "voice_ai_section") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_preferences_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Language,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.settings_language_label),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SpeechLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = settings.speechLanguage == lang,
                                onClick = { onSelectLanguage(lang) },
                                label = { Text(lang.displayName) },
                                modifier = Modifier.testTag("lang_chip_${lang.name}")
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    SwitchRow(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "Gemini AI aqlli yo‘naltirish",
                        subtitle = "Oddiy buyruq bo‘lmasa, Gemini AI avtomatik tushunadi va savollarga javob beradi",
                        checked = settings.autoAiRouting,
                        onCheckedChange = onToggleAutoAiRouting,
                        testTag = "ai_routing_switch"
                    )

                    SwitchRow(
                        icon = Icons.Rounded.Mic,
                        title = stringResource(R.string.chip_tts_on),
                        subtitle = "Buyruq natijalari va AI javoblarini ovozda o‘qib eshittiradi",
                        checked = settings.ttsEnabled,
                        onCheckedChange = onToggleTts,
                        testTag = "tts_switch"
                    )

                    SwitchRow(
                        icon = Icons.Rounded.Mic,
                        title = stringResource(R.string.chip_continuous),
                        subtitle = "Javob tugagach mikrofonni avtomatik qayta yoqadi",
                        checked = settings.continuousListening,
                        onCheckedChange = onToggleContinuousListening,
                        testTag = "continuous_switch"
                    )

                    SwitchRow(
                        icon = Icons.Rounded.AccessibilityNew,
                        title = stringResource(R.string.chip_numbers_overlay),
                        subtitle = "Ekrandagi bosiladigan tugmalarga 1, 2, 3… raqamlarini chiqaradi",
                        checked = settings.showNumbersOverlay,
                        onCheckedChange = { enable ->
                            if (!permissions.isAccessibilityEnabled) {
                                onOpenAccessibilitySettings()
                            } else {
                                onToggleNumbersOverlay(enable)
                            }
                        },
                        testTag = "overlay_numbers_switch"
                    )
                }
            }
        }

        item(key = "ai_architecture_info") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Gemini AI & Gradle APK tayyorligi",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Gemini AI (gemini-3.8-flash) Firebase AI Logic va App Check orqali ulangan — ilova ichida alohida API kalit kiritish shart emas. Loyihada Gradle Wrapper (gradlew) ham tayyorlangan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }

        item(key = "clear_history") {
            OutlinedButton(
                onClick = onClearHistory,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("clear_history_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(stringResource(R.string.settings_clear_history))
            }
        }
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    isGranted: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
    actionEnabled: Boolean,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = if (isGranted) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
            contentDescription = null,
            tint = if (isGranted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.size(24.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (actionEnabled) {
            Button(
                onClick = onAction,
                modifier = Modifier.testTag(testTag)
            ) {
                Text(actionLabel)
            }
        } else {
            FilledTonalButton(
                onClick = {},
                enabled = false,
                modifier = Modifier.testTag(testTag)
            ) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun SwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
