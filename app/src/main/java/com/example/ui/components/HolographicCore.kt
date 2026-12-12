package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.CoreAnimState
import com.example.ui.theme.GojoAmberAlert
import com.example.ui.theme.GojoCyanGlow
import com.example.ui.theme.GojoElectricBlue
import com.example.ui.theme.GojoNeonIce
import com.example.ui.theme.GojoTextSecondary
import com.example.ui.theme.GojoVoidBlack
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun HolographicCore(
    coreState: CoreAnimState,
    audioLevel: Float,
    partialTranscript: String,
    onCoreTap: () -> Unit,
    modifier: Modifier = Modifier,
    coreDiameter: Dp = 176.dp,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "gojo_core_anim")

    val slowRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12_000, easing = LinearEasing),
        ),
        label = "slow_rot",
    )

    val fastRotation by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (coreState == CoreAnimState.THINKING) 1_800 else 6_500,
                easing = LinearEasing,
            ),
        ),
        label = "fast_rot",
    )

    val breathePulse by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breathe",
    )

    val speakerWave by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
        ),
        label = "speak_wave",
    )

    val smoothedAudio by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 110),
        label = "audio_smooth",
    )

    val accentColor by animateColorAsState(
        targetValue = when (coreState) {
            CoreAnimState.IDLE -> GojoElectricBlue
            CoreAnimState.WAKE_STANDBY -> GojoCyanGlow.copy(alpha = 0.85f)
            CoreAnimState.LISTENING -> GojoCyanGlow
            CoreAnimState.THINKING -> GojoNeonIce
            CoreAnimState.SPEAKING -> GojoCyanGlow
            CoreAnimState.AWAITING_CONFIRMATION -> GojoAmberAlert
        },
        animationSpec = tween(250),
        label = "core_accent",
    )

    val statusText = when (coreState) {
        CoreAnimState.IDLE -> "ONLINE • TAP CORE TO SPEAK"
        CoreAnimState.WAKE_STANDBY -> stringResource(R.string.status_idle)
        CoreAnimState.LISTENING -> stringResource(R.string.status_listening)
        CoreAnimState.THINKING -> stringResource(R.string.status_thinking)
        CoreAnimState.SPEAKING -> stringResource(R.string.status_speaking)
        CoreAnimState.AWAITING_CONFIRMATION -> stringResource(R.string.status_confirm)
    }

    val interactionSource = remember { MutableInteractionSource() }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(coreDiameter)
                .clip(CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(bounded = false, color = GojoCyanGlow),
                    onClick = onCoreTap,
                )
                .testTag("gojo_holographic_core"),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxRadius = size.minDimension / 2f

                // Ambient radial aura
                val auraScale = when (coreState) {
                    CoreAnimState.LISTENING -> 0.9f + smoothedAudio * 0.14f
                    CoreAnimState.SPEAKING -> 0.94f + 0.08f * sin(speakerWave)
                    else -> breathePulse * 0.94f
                }
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.34f),
                            GojoElectricBlue.copy(alpha = 0.16f),
                            Color.Transparent,
                        ),
                        center = center,
                        radius = maxRadius * auraScale,
                    ),
                    radius = maxRadius,
                    center = center,
                )

                // Outer segmented HUD ring
                val outerRadius = maxRadius * 0.88f
                rotate(degrees = slowRotation, pivot = center) {
                    val arcSize = Size(outerRadius * 2f, outerRadius * 2f)
                    val topLeft = Offset(center.x - outerRadius, center.y - outerRadius)
                    for (i in 0 until 4) {
                        drawArc(
                            color = accentColor.copy(alpha = if (coreState == CoreAnimState.IDLE) 0.55f else 0.9f),
                            startAngle = i * 90f + 10f,
                            sweepAngle = 56f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }
                }

                // Counter-rotating neural orbital ring
                val midRadius = maxRadius * 0.76f
                rotate(degrees = fastRotation, pivot = center) {
                    val arcSize = Size(midRadius * 2f, midRadius * 2f)
                    val topLeft = Offset(center.x - midRadius, center.y - midRadius)
                    val sweep = if (coreState == CoreAnimState.THINKING) 100f else 68f
                    for (i in 0 until 3) {
                        drawArc(
                            color = GojoElectricBlue.copy(alpha = 0.9f),
                            startAngle = i * 120f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }
                }

                // Voice listening ripple or speaking equalizer bars
                if (coreState == CoreAnimState.LISTENING) {
                    val pulseR = maxRadius * (0.68f + smoothedAudio * 0.27f)
                    drawCircle(
                        color = GojoCyanGlow.copy(alpha = 0.35f + smoothedAudio * 0.45f),
                        radius = pulseR,
                        center = center,
                        style = Stroke(width = 2.dp.toPx()),
                    )
                } else if (coreState == CoreAnimState.SPEAKING) {
                    val barCount = 24
                    val innerR = maxRadius * 0.64f
                    for (i in 0 until barCount) {
                        val angle = (i.toFloat() / barCount) * (2f * PI.toFloat())
                        val barMagnitude = 6.dp.toPx() + 10.dp.toPx() * (0.5f + 0.5f * sin(speakerWave + i * 0.7f))
                        val start = Offset(
                            center.x + cos(angle) * innerR,
                            center.y + sin(angle) * innerR,
                        )
                        val end = Offset(
                            center.x + cos(angle) * (innerR + barMagnitude),
                            center.y + sin(angle) * (innerR + barMagnitude),
                        )
                        drawLine(
                            color = GojoCyanGlow.copy(alpha = 0.85f),
                            start = start,
                            end = end,
                            strokeWidth = 2.2.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }

            // Inner glowing avatar lens
            Box(
                modifier = Modifier
                    .size(coreDiameter * 0.58f)
                    .clip(CircleShape)
                    .background(GojoVoidBlack),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_gojo_avatar_1797049236532),
                    contentDescription = stringResource(R.string.core_desc),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = statusText,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
            color = accentColor,
            textAlign = TextAlign.Center,
        )

        if (partialTranscript.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "“$partialTranscript”",
                style = MaterialTheme.typography.bodySmall,
                color = GojoTextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
        }
    }
}
