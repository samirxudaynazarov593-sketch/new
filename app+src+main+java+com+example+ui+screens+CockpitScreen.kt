package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.commands.ExecutionOrigin
import com.example.data.AssistantMode
import com.example.data.VoicePilotSettings
import com.example.ui.AiGenerationUiState
import com.example.ui.ConversationEntry
import com.example.ui.PermissionSnapshot
import com.example.ui.components.AcousticHeroCard
import com.example.voice.SpeechRecognitionState

@Composable
fun CockpitScreen(
    speechState: SpeechRecognitionState,
    aiState: AiGenerationUiState,
    settings: VoicePilotSettings,
    permissions: PermissionSnapshot,
    feed: List<ConversationEntry>,
    onMicClick: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onSubmitQuery: (String) -> Unit,
    onModeChange: (AssistantMode) -> Unit,
    onToggleTts: (Boolean) -> Unit,
    onToggleNumbersOverlay: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var inputText by rememberSaveable { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 760.dp)
    ) {
        // Readiness status bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatusPill(
                label = if (permissions.hasMicPermission) {
                    stringResource(R.string.status_mic_ready)
                } else {
                    stringResource(R.string.status_mic_needed)
                },
                icon = Icons.Rounded.Mic,
                isActive = permissions.hasMicPermission,
                onClick = {
                    if (!permissions.hasMicPermission) onRequestMicPermission() else onMicClick()
                },
                testTag = "status_mic_pill"
            )

            StatusPill(
                label = if (permissions.isAccessibilityEnabled) {
                    stringResource(R.string.status_accessibility_active)
                } else {
                    stringResource(R.string.status_accessibility_off)
                },
                icon = if (permissions.isAccessibilityEnabled) {
                    Icons.Rounded.AccessibilityNew
                } else {
                    Icons.Outlined.AccessibilityNew
                },
                isActive = permissions.isAccessibilityEnabled,
                onClick = onOpenAccessibilitySettings,
                testTag = "status_a11y_pill"
            )

            StatusPill(
                label = stringResource(R.string.status_ai_ready),
                icon = Icons.Rounded.AutoAwesome,
                isActive = true,
                onClick = {
                    val next = if (settings.assistantMode == AssistantMode.AUTO_SMART) {
                        AssistantMode.AI_ONLY
                    } else {
                        AssistantMode.AUTO_SMART
                    }
                    onModeChange(next)
                },
                testTag = "status_ai_pill"
            )
        }

        // Scrollable cockpit + feed
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "hero_orb") {
                AcousticHeroCard(
                    speechState = speechState,
                    aiState = aiState,
                    hasMicPermission = permissions.hasMicPermission,
                    onMicClick = onMicClick
                )
            }

            item(key = "quick_toggles") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = settings.assistantMode == AssistantMode.AUTO_SMART,
                        onClick = { onModeChange(AssistantMode.AUTO_SMART) },
                        label = { Text(stringResource(R.string.mode_auto)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.testTag("mode_auto_chip")
                    )

                    FilterChip(
                        selected = settings.assistantMode == AssistantMode.AI_ONLY,
                        onClick = { onModeChange(AssistantMode.AI_ONLY) },
                        label = { Text(stringResource(R.string.mode_ai_only)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.testTag("mode_ai_chip")
                    )

                    FilterChip(
                        selected = settings.ttsEnabled,
                        onClick = { onToggleTts(!settings.ttsEnabled) },
                        label = { Text(stringResource(R.string.chip_tts_on)) },
                        leadingIcon = {
                            Icon(
                                imageVector = if (settings.ttsEnabled) {
                                    Icons.AutoMirrored.Rounded.VolumeUp
                                } else {
                                    Icons.Outlined.VolumeOff
                                },
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.testTag("toggle_tts_chip")
                    )

                    FilterChip(
                        selected = settings.showNumbersOverlay,
                        onClick = {
                            if (!permissions.isAccessibilityEnabled) {
                                onOpenAccessibilitySettings()
                            } else {
                                onToggleNumbersOverlay(!settings.showNumbersOverlay)
                            }
                        },
                        label = { Text(stringResource(R.string.chip_numbers_overlay)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.FormatListNumbered,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.testTag("toggle_numbers_chip")
                    )
                }
            }

            if (feed.isEmpty()) {
                item(key = "empty_state") {
                    EmptyCockpitCard(onExampleClick = onSubmitQuery)
                }
            } else {
                items(items = feed, key = { it.id }) { entry ->
                    ConversationCard(
                        entry = entry,
                        onOpenAccessibilitySettings = onOpenAccessibilitySettings
                    )
                }
            }
        }

        // Bottom text input bar
        Surface(
            tonalElevation = 3.dp,
            color = MaterialTheme.colorScheme.surface
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.input_hint),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (inputText.isNotBlank()) {
                                onSubmitQuery(inputText)
                                inputText = ""
                            }
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("query_text_input")
                )

                FilledIconButton(
                    onClick = {
                        if (inputText.isNotBlank()) {
                            onSubmitQuery(inputText)
                            inputText = ""
                        }
                    },
                    enabled = inputText.isNotBlank(),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("send_query_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = stringResource(R.string.send_command_cd)
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusPill(
    label: String,
    icon: ImageVector,
    isActive: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val containerColor = if (isActive) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)
    }
    val contentColor = if (isActive) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onTertiaryContainer
    }

    Surface(
        shape = CircleShape,
        color = containerColor,
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun EmptyCockpitCard(onExampleClick: (String) -> Unit) {
    val examples = listOf(
        "Telegramni och",
        "YouTube ni och",
        "Pastga aylantir",
        "Fonar yoq",
        "O‘zbekiston poytaxti haqida qisqacha gapir"
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.empty_feed_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.empty_feed_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Sinab ko‘rish uchun bosing:",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                examples.forEachIndexed { idx, prompt ->
                    AssistChip(
                        onClick = { onExampleClick(prompt) },
                        label = { Text(prompt) },
                        modifier = Modifier.testTag("example_chip_$idx")
                    )
                }
            }
        }
    }
}

@Composable
private fun ConversationCard(
    entry: ConversationEntry,
    onOpenAccessibilitySettings: () -> Unit
) {
    val isAi = entry.origin != ExecutionOrigin.LOCAL_COMMAND
    val accentColor = when {
        !entry.success -> MaterialTheme.colorScheme.error
        isAi -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.primary
    }
    val originLabel = when (entry.origin) {
        ExecutionOrigin.LOCAL_COMMAND -> "VoicePilot Buyruq"
        ExecutionOrigin.GEMINI_AI_ACTION -> "Gemini AI → Buyruq"
        ExecutionOrigin.GEMINI_AI_ANSWER -> "Gemini AI"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = when {
                            !entry.success -> Icons.Rounded.ErrorOutline
                            isAi -> Icons.Rounded.AutoAwesome
                            else -> Icons.Rounded.CheckCircle
                        },
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = originLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = accentColor,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
            ) {
                Text(
                    text = "Siz: «${entry.userQuery}»",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            if (entry.isStreaming) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            if (entry.responseText.isNotBlank()) {
                Text(
                    text = entry.responseText,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (entry.needsAccessibilitySetup) {
                TextButton(
                    onClick = onOpenAccessibilitySettings,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.tertiary
                    ),
                    modifier = Modifier.testTag("card_open_a11y_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Maxsus imkoniyatlarni yoqish")
                }
            }
        }
    }
}
