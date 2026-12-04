package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.AiGenerationUiState
import com.example.voice.SpeechRecognitionState

@Composable
fun AcousticHeroCard(
    speechState: SpeechRecognitionState,
    aiState: AiGenerationUiState,
    hasMicPermission: Boolean,
    onMicClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isListening = speechState is SpeechRecognitionState.Listening
    val isThinking = aiState is AiGenerationUiState.Loading || aiState is AiGenerationUiState.Streaming
    val rms = (speechState as? SpeechRecognitionState.Listening)?.rmsLevel ?: 0f
    val partialText = (speechState as? SpeechRecognitionState.Listening)?.partialTranscript.orEmpty()

    val animatedRms by animateFloatAsState(
        targetValue = if (isListening) rms else 0f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 350f),
        label = "rms_anim"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "orb_pulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 4.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_voice_hero_banner),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .alpha(0.28f)
            )

            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier.size(152.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val maxRadius = size.minDimension / 2f

                        val ringColor = when {
                            isListening -> primaryColor
                            isThinking -> secondaryColor
                            !hasMicPermission -> tertiaryColor
                            else -> primaryColor
                        }

                        val baseScale = if (isListening) (0.72f + animatedRms * 0.28f) else pulse * 0.72f

                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    ringColor.copy(alpha = if (isListening) 0.34f else 0.16f),
                                    Color.Transparent
                                ),
                                center = center,
                                radius = maxRadius
                            ),
                            radius = maxRadius * (if (isListening) 0.85f + animatedRms * 0.15f else 0.9f),
                            center = center
                        )

                        drawCircle(
                            color = ringColor.copy(alpha = if (isListening) 0.65f else 0.25f),
                            radius = maxRadius * baseScale,
                            center = center,
                            style = Stroke(width = 2.5.dp.toPx())
                        )

                        drawCircle(
                            color = secondaryColor.copy(alpha = if (isListening || isThinking) 0.45f else 0.15f),
                            radius = maxRadius * (0.58f + animatedRms * 0.2f),
                            center = center,
                            style = Stroke(width = 1.5.dp.toPx())
                        )
                    }

                    val orbBrush = when {
                        isListening -> Brush.linearGradient(listOf(primaryColor, secondaryColor))
                        isThinking -> Brush.linearGradient(listOf(secondaryColor, primaryColor))
                        !hasMicPermission -> Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.surfaceVariant,
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                        )
                        else -> Brush.linearGradient(
                            listOf(
                                primaryColor.copy(alpha = 0.92f),
                                secondaryColor.copy(alpha = 0.85f)
                            )
                        )
                    }

                    val cdText = if (isListening) {
                        stringResource(R.string.stop_listening_cd)
                    } else {
                        stringResource(R.string.mic_button_cd)
                    }

                    Box(
                        modifier = Modifier
                            .size(84.dp)
                            .clip(CircleShape)
                            .background(orbBrush)
                            .border(
                                width = 2.dp,
                                color = Color.White.copy(alpha = 0.25f),
                                shape = CircleShape
                            )
                            .clickable(onClick = onMicClick)
                            .testTag("mic_orb_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        val icon = when {
                            !hasMicPermission -> Icons.Rounded.MicOff
                            isListening -> Icons.Rounded.Stop
                            isThinking -> Icons.Rounded.AutoAwesome
                            else -> Icons.Rounded.Mic
                        }
                        val tint = if (!hasMicPermission) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onPrimary
                        }
                        Icon(
                            imageVector = icon,
                            contentDescription = cdText,
                            tint = tint,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                val headlineText = when {
                    !hasMicPermission -> stringResource(R.string.mic_grant_prompt)
                    isListening -> if (partialText.isNotBlank()) "«$partialText»" else stringResource(R.string.mic_listening)
                    isThinking -> stringResource(R.string.mic_thinking)
                    else -> stringResource(R.string.mic_tap_to_speak)
                }

                Text(
                    text = headlineText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (speechState is SpeechRecognitionState.Error) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = speechState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                } else if (isListening) {
                    Spacer(modifier = Modifier.height(4.dp))
                    androidx.compose.foundation.layout.Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = primaryColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Buyruq ayting yoki Gemini AI ga savol bering",
                            style = MaterialTheme.typography.labelMedium,
                            color = primaryColor
                        )
                    }
                }
            }
        }
    }
}
