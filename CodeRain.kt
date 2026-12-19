package com.sagar.prometheus.ui

import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** Lightweight green code background. Frame rate is low (and drops further in standby) to save battery. */
@Composable
fun CodeRain(intensity: Float, modifier: Modifier = Modifier) {
    val sizePx = with(LocalDensity.current) { 14.dp.toPx() }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(intensity) {
        while (true) {
            delay(if (intensity > 0.4f) 70L else 240L)
            tick++
        }
    }
    val paint = remember {
        android.graphics.Paint().apply {
            isAntiAlias = true
            typeface = Typeface.MONOSPACE
            color = android.graphics.Color.rgb(16, 229, 139)
        }
    }
    val chars = "01{}[]<>/;=+*ABCDEF"
    Canvas(modifier) {
        paint.textSize = sizePx
        val cols = (size.width / sizePx).toInt() + 1
        val rows = (size.height / sizePx).toInt() + 1
        drawIntoCanvas { cv ->
            for (c in 0 until cols) {
                val speed = 1 + (c * 7) % 3
                val head = ((tick * speed) / 2 + c * 13) % (rows + 8) - 4
                for (k in 0 until 8) {
                    val row = head - k
                    if (row < 0 || row >= rows) continue
                    paint.alpha = (255 * intensity * (1f - k / 8f)).toInt().coerceIn(0, 255)
                    val ch = chars[(c * 31 + row * 17 + tick / 3) % chars.length]
                    cv.nativeCanvas.drawText(ch.toString(), c * sizePx, (row + 1) * sizePx, paint)
                }
            }
        }
    }
}
