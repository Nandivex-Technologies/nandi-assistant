package com.nandi.assistant.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import com.nandi.assistant.voice.session.VoiceState
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

private const val SAMPLES = 64
private const val LAYERS = 10
private const val CYCLE_MS = 6500

/** The ribbon drifts slowly while nothing is happening, so 30 steps a second look the same as every frame. */
private const val IDLE_STEPS = CYCLE_MS * 30 / 1000

/** The ribbon's gradient end colours for a state, in the Nandi blue family. */
fun ribbonColors(voiceState: VoiceState): Pair<Color, Color> = when (voiceState) {
    VoiceState.LISTENING -> Color(0xFF7A3CE0) to Color(0xFFC9A0FF)
    VoiceState.SPEAKING -> Color(0xFF9B5CF0) to Color(0xFFE0C6FF)
    VoiceState.ERROR -> Color(0xFFD9650F) to Color(0xFFFFB347)
    else -> Color(0xFF5A24B0) to Color(0xFF7A3CE0)
}

/**
 * A tapered, luminous ribbon driven by the real microphone and playback level.
 * Nested translucent bands give a soft glow without blur or bitmaps.
 */
@Composable
fun VoiceRibbon(voiceState: VoiceState, amplitude: () -> Float, modifier: Modifier = Modifier) {
    val live = voiceState == VoiceState.LISTENING || voiceState == VoiceState.SPEAKING
    val (leftTarget, rightTarget) = ribbonColors(voiceState)
    val left by animateColorAsState(leftTarget, tween(900), label = "ribbonLeft")
    val right by animateColorAsState(rightTarget, tween(900), label = "ribbonRight")
    val motion = rememberInfiniteTransition(label = "ribbon")
    // Animated values are read in the draw phase, so the rest of the screen does not recompose every frame.
    val phase = motion.animateFloat(
        0f, (2 * PI).toFloat(), infiniteRepeatable(tween(CYCLE_MS, easing = LinearEasing)), label = "ribbonFlow"
    )
    // The canvas redraws only when this changes: every frame during a conversation, in fewer steps while idle.
    val shownPhase = remember(live, phase) {
        derivedStateOf {
            if (live) phase.value
            else (2 * PI).toFloat().let { cycle -> floor(phase.value / cycle * IDLE_STEPS) * cycle / IDLE_STEPS }
        }
    }
    val level = animateFloatAsState(
        if (live) amplitude().let { if (it.isFinite()) it.coerceIn(0f, 1f) else 0f } else 0f,
        tween(160), label = "ribbonLevel"
    )
    val path = remember { Path() }
    val shape = remember { RibbonShape() }
    Canvas(modifier) {
        val p = shownPhase.value
        val strength = level.value
        val gradient = Brush.horizontalGradient(listOf(Color.Transparent, left, right, Color.Transparent))
        shape.update(p, strength, size.height)
        for (layer in LAYERS downTo 1) {
            val spread = layer / LAYERS.toFloat()
            path.reset()
            for (i in 0..SAMPLES) {
                val py = shape.centre[i] - shape.upper[i] * spread
                if (i == 0) path.moveTo(0f, py) else path.lineTo(size.width * shape.t[i], py)
            }
            for (i in SAMPLES downTo 0) path.lineTo(size.width * shape.t[i], shape.centre[i] + shape.lower[i] * spread)
            path.close()
            drawPath(path, gradient, alpha = 0.08f + (1f - spread) * 0.11f)
        }
        path.reset()
        for (i in 0..SAMPLES) {
            if (i == 0) path.moveTo(0f, shape.centre[i]) else path.lineTo(size.width * shape.t[i], shape.centre[i])
        }
        drawPath(path, gradient, alpha = 0.8f, style = Stroke(width = 1.2f * density))
    }
}

/** One frame's geometry, computed once and shared by every band: a band only scales how far it reaches. */
private class RibbonShape {
    val t = FloatArray(SAMPLES + 1) { it / SAMPLES.toFloat() }
    private val taper = FloatArray(SAMPLES + 1) { sin(t[it] * PI).toFloat() }
    val centre = FloatArray(SAMPLES + 1)
    val upper = FloatArray(SAMPLES + 1)
    val lower = FloatArray(SAMPLES + 1)

    fun update(phase: Float, strength: Float, height: Float) {
        val width = height * (0.035f + strength * 0.055f)
        for (i in 0..SAMPLES) {
            centre[i] = height * (0.5f +
                sin(t[i] * 5.2f - phase) * (0.16f + strength * 0.16f) +
                sin(t[i] * 9f + phase) * 0.025f)
            upper[i] = width * taper[i] * (1.2f + sin(t[i] * 7f + phase) * 0.65f) * 3.0f
            lower[i] = width * taper[i] * 0.65f
        }
    }
}
