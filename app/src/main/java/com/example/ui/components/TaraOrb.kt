package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DetectedEmotion
import com.example.data.VoiceInteractionState
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun TaraOrb(
    voiceState: VoiceInteractionState,
    amplitude: Float,
    emotion: DetectedEmotion,
    size: Dp = 180.dp,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "tara_orb")

    val breath by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath"
    )

    val rotationAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (voiceState == VoiceInteractionState.THINKING) 3200 else 12000,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )

    val smoothAmp by animateFloatAsState(
        targetValue = amplitude.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 350f),
        label = "amplitude"
    )

    val auraColor by animateColorAsState(
        targetValue = emotion.auraColor,
        animationSpec = tween(700),
        label = "aura_color"
    )

    val secondaryColor = MaterialTheme.colorScheme.tertiary
    val reactiveScale = when (voiceState) {
        VoiceInteractionState.LISTENING -> 1.0f + (smoothAmp * 0.14f)
        VoiceInteractionState.SPEAKING -> 1.0f + (smoothAmp * 0.18f)
        VoiceInteractionState.THINKING -> breath * 1.03f
        VoiceInteractionState.IDLE -> breath
    }

    Box(
        modifier = modifier
            .size(size)
            .let { base ->
                if (onClick != null) {
                    base
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onClick)
                } else base
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val maxRadius = this.size.minDimension / 2f

            // Outer ambient radial halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        auraColor.copy(alpha = 0.42f + smoothAmp * 0.25f),
                        secondaryColor.copy(alpha = 0.16f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = maxRadius
                ),
                radius = maxRadius,
                center = center
            )

            // Reactive harmonic rings
            val ringCount = 3
            for (i in 0 until ringCount) {
                val factor = 0.66f + i * 0.11f + smoothAmp * (0.04f * (i + 1))
                val r = maxRadius * factor * if (voiceState == VoiceInteractionState.IDLE) breath else 1f
                drawCircle(
                    color = if (i % 2 == 0) {
                        auraColor.copy(alpha = 0.48f - i * 0.12f)
                    } else {
                        secondaryColor.copy(alpha = 0.36f - i * 0.08f)
                    },
                    radius = r.coerceAtMost(maxRadius * 0.98f),
                    center = center,
                    style = Stroke(width = (2.5f - i * 0.5f).dp.toPx())
                )
            }

            // Orbiting starlight sparkles when thinking or speaking
            if (voiceState != VoiceInteractionState.IDLE) {
                val orbitR = maxRadius * 0.78f
                val count = 6
                for (i in 0 until count) {
                    val angleRad = Math.toRadians((rotationAngle + i * (360.0 / count)))
                    val x = center.x + (orbitR * cos(angleRad)).toFloat()
                    val y = center.y + (orbitR * sin(angleRad)).toFloat()
                    drawCircle(
                        color = if (i % 2 == 0) auraColor else Color.White.copy(alpha = 0.85f),
                        radius = (3.5f + smoothAmp * 3f).dp.toPx(),
                        center = Offset(x, y)
                    )
                }
            }
        }

        Image(
            painter = painterResource(id = R.drawable.img_tara_orb_1796050013292),
            contentDescription = stringResource(R.string.cd_tara_avatar),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size * 0.62f)
                .scale(reactiveScale)
                .clip(CircleShape)
                .border(
                    width = 2.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            auraColor.copy(alpha = 0.9f),
                            secondaryColor.copy(alpha = 0.7f)
                        )
                    ),
                    shape = CircleShape
                )
        )
    }
}
