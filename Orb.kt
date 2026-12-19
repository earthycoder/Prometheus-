package com.sagar.prometheus.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import com.sagar.prometheus.core.Orb as OrbState
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun OrbView(state: OrbState, level: Float, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "orb")
    val phase by t.animateFloat(0f, 1f, infiniteRepeatable(tween(6000, easing = LinearEasing)), label = "phase")
    val pulse by t.animateFloat(0f, 1f, infiniteRepeatable(tween(800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse")
    val glow by animateFloatAsState(
        when (state) {
            OrbState.STANDBY -> 0.45f
            OrbState.LISTENING -> 0.95f
            OrbState.THINKING -> 0.7f
            OrbState.SPEAKING -> 0.85f
            OrbState.ERROR -> 0.6f
        }, tween(400), label = "glow"
    )
    val tint = if (state == OrbState.ERROR) Danger else Emerald

    Canvas(modifier) {
        val r = size.minDimension / 2f
        val c = Offset(size.width / 2f, size.height / 2f + sin(phase * 2f * PI.toFloat()) * r * 0.03f)
        val scale = when (state) {
            OrbState.LISTENING -> 1f + 0.18f * level
            OrbState.SPEAKING -> 1f + 0.07f * pulse
            OrbState.THINKING -> 1f + 0.03f * pulse
            else -> 1f
        }
        drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = 0.40f * glow), Color.Transparent), center = c, radius = r), radius = r, center = c)
        val cr = r * 0.46f * scale
        drawCircle(
            Brush.radialGradient(
                listOf(Mint.copy(alpha = 0.95f), tint.copy(alpha = 0.85f), Forest),
                center = c + Offset(-cr * 0.25f, -cr * 0.25f), radius = cr * 1.4f
            ), radius = cr, center = c
        )
        val speed = if (state == OrbState.THINKING) 3 else 1
        for (i in 0..2) {
            val rr = r * (0.62f + 0.12f * i) * (1f + (if (state == OrbState.LISTENING) 0.05f * level else 0f))
            drawCircle(tint.copy(alpha = 0.12f + 0.10f * glow), radius = rr, center = c, style = Stroke(1.5f))
            val dir = if (i % 2 == 0) 1 else -1
            drawArc(
                Cyan.copy(alpha = 0.5f + 0.4f * glow),
                startAngle = phase * 360f * speed * (i + 1) * dir,
                sweepAngle = 70f + 30f * i, useCenter = false,
                topLeft = Offset(c.x - rr, c.y - rr), size = Size(rr * 2, rr * 2),
                style = Stroke(width = 3f)
            )
        }
    }
}
