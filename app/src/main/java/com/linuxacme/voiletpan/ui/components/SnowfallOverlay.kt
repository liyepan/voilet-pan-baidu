package com.linuxacme.voiletpan.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private data class Snowflake(
    val xFraction: Float,
    val yOffset: Float,
    val radiusDp: Float,
    val speedFactor: Float,
    val swayAmpDp: Float,
    val swayPhase: Float,
    val rotationOffset: Float,
    val alpha: Float
)

@Composable
fun SnowfallOverlay(
    darkTheme: Boolean,
    modifier: Modifier = Modifier
) {
    val flakes = remember {
        val rng = Random(20261225)
        List(22) {
            Snowflake(
                xFraction = rng.nextFloat(),
                yOffset = rng.nextFloat(),
                radiusDp = 3.2f + rng.nextFloat() * 3.4f,
                speedFactor = 0.55f + rng.nextFloat() * 0.65f,
                swayAmpDp = 6f + rng.nextFloat() * 12f,
                swayPhase = rng.nextFloat() * (2f * PI.toFloat()),
                rotationOffset = rng.nextFloat() * PI.toFloat(),
                alpha = if (darkTheme) 0.22f + rng.nextFloat() * 0.26f else 0.20f + rng.nextFloat() * 0.20f
            )
        }
    }

    val transition = rememberInfiniteTransition(label = "christmas_snowfall")
    val tick by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 18000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "snow_tick"
    )

    // Soft silver-gold crystalline tint on light warm ivory; crisp white on dark winter pine
    val flakeTint = if (darkTheme) Color(0xFFFFFFFF) else Color(0xFFCBB6A8)

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val strokePx = 1.0.dp.toPx()

        for (flake in flakes) {
            val progressY = (flake.yOffset + tick * flake.speedFactor) % 1f
            val y = progressY * (h + 40f) - 20f
            val swayPx = sin((progressY * 2f * PI + flake.swayPhase).toDouble()).toFloat() * flake.swayAmpDp.dp.toPx()
            val x = (flake.xFraction * w + swayPx).coerceIn(0f, w)
            val r = flake.radiusDp.dp.toPx()
            val color = flakeTint.copy(alpha = flake.alpha)
            val rot = flake.rotationOffset + progressY * 1.4f

            // Draw a crisp 6-pointed snowflake crystal (3 intersecting axes)
            for (axis in 0 until 3) {
                val angle = rot + axis * (PI.toFloat() / 3f)
                val dx = cos(angle.toDouble()).toFloat() * r
                val dy = sin(angle.toDouble()).toFloat() * r
                drawLine(
                    color = color,
                    start = Offset(x - dx, y - dy),
                    end = Offset(x + dx, y + dy),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}
