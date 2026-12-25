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
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

private data class Snowflake(
    val xFraction: Float,
    val yOffset: Float,
    val radiusDp: Float,
    val speedFactor: Float,
    val swayAmpDp: Float,
    val swayPhase: Float,
    val alpha: Float
)

@Composable
fun SnowfallOverlay(
    darkTheme: Boolean,
    modifier: Modifier = Modifier
) {
    val flakes = remember {
        val rng = Random(20261225)
        List(28) {
            Snowflake(
                xFraction = rng.nextFloat(),
                yOffset = rng.nextFloat(),
                radiusDp = 2.0f + rng.nextFloat() * 3.0f,
                speedFactor = 0.65f + rng.nextFloat() * 0.75f,
                swayAmpDp = 6f + rng.nextFloat() * 14f,
                swayPhase = rng.nextFloat() * (2f * PI.toFloat()),
                alpha = 0.28f + rng.nextFloat() * 0.35f
            )
        }
    }

    val transition = rememberInfiniteTransition(label = "christmas_snowfall")
    val tick by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "snow_tick"
    )

    val flakeTint = if (darkTheme) Color(0xFFFFFFFF) else Color(0xFFDCEBFF)

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        for (flake in flakes) {
            val progressY = (flake.yOffset + tick * flake.speedFactor) % 1f
            val y = progressY * (h + 40f) - 20f
            val swayPx = sin((progressY * 2f * PI + flake.swayPhase).toDouble()).toFloat() * flake.swayAmpDp.dp.toPx()
            val x = (flake.xFraction * w + swayPx).coerceIn(0f, w)
            drawCircle(
                color = flakeTint.copy(alpha = flake.alpha),
                radius = flake.radiusDp.dp.toPx(),
                center = Offset(x, y)
            )
        }
    }
}
