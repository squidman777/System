package com.me.system

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Slowly drifting colour light behind the glass. Still when motion is reduced. */
@Composable
fun Modifier.aurora(moving: Boolean): Modifier {
    val t = if (moving) rememberInfiniteTransition(label = "aurora").animateFloat(
        0f, 1f, infiniteRepeatable(tween(12000, easing = LinearEasing), RepeatMode.Reverse), label = "drift").value
        else 0.5f
    return drawBehind {
        drawRect(Color(0xFF04060C))
        fun glow(color: Color, x: Float, y: Float) {
            val centre = Offset(size.width * x, size.height * y)
            drawCircle(Brush.radialGradient(listOf(color, Color.Transparent), centre, size.width), size.width, centre)
        }
        glow(Color(0x552A7BFF), t, 0.15f)
        glow(Color(0x447B3CFF), 1f - t, 0.75f)
        glow(Color(0x2200E5C8), 0.3f + t * 0.4f, 0.5f)
    }
}

/** Frosted-glass look: a soft sheen with a bright top edge. */
fun Modifier.glass(): Modifier {
    val shape = RoundedCornerShape(28.dp)
    return clip(shape)
        .background(Brush.linearGradient(listOf(Color(0x24FFFFFF), Color(0x0AFFFFFF), Color(0x14A8D8FF))))
        .border(1.dp, Brush.verticalGradient(listOf(Color(0x66FFFFFF), Color(0x12FFFFFF))), shape)
}

/** A short chime that follows the phone's system volume and silent mode. */
@Composable
fun rememberChime(): () -> Unit {
    val tone = remember { runCatching { ToneGenerator(AudioManager.STREAM_SYSTEM, 30) }.getOrNull() }
    DisposableEffect(tone) { onDispose { tone?.release() } }
    return { tone?.startTone(ToneGenerator.TONE_PROP_ACK, 70) }
}
