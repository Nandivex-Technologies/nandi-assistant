package com.nandi.assistant.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.nandi.assistant.ui.theme.ActivePalette
import com.nandi.assistant.voice.session.VoiceState
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

private const val SAMPLES = 64
private const val LAYERS = 10
private const val TURN = (2 * PI).toFloat()

/** How quickly the wave grows toward a louder level and settles back to a quieter one. */
private const val RISE_SECONDS = 0.04f
private const val FALL_SECONDS = 0.25f

/** One full drift of the quiet wave, and how much slower it moves while no conversation is running. */
private const val FLOW_SECONDS = 6.5f
private const val IDLE_FLOW = 0.6f

/** The ribbon's gradient end colours for a state, in the Nandi purple family. */
fun ribbonColors(voiceState: VoiceState): Pair<Color, Color> = when (voiceState) {
    VoiceState.LISTENING -> Color(0xFF7A3CE0) to Color(0xFFC9A0FF)
    VoiceState.SPEAKING -> Color(0xFF9B5CF0) to Color(0xFFE0C6FF)
    VoiceState.ERROR -> Color(0xFFD9650F) to Color(0xFFFFB347)
    else -> Color(0xFF7A3CE0) to Color(0xFFA975F5)
}

/**
 * A tapered, luminous ribbon driven by the real microphone and playback level: quiet it only drifts, and the voice
 * supplies most of its height, so every word is clearly visible. Nested translucent bands give a soft glow without
 * blur or bitmaps.
 */
@Composable
fun VoiceRibbon(voiceState: VoiceState, amplitude: () -> Float, modifier: Modifier = Modifier) {
    val live = voiceState == VoiceState.LISTENING || voiceState == VoiceState.SPEAKING
    val (leftTarget, rightTarget) = ribbonColors(voiceState)
    val left by animateColorAsState(leftTarget, tween(900), label = "ribbonLeft")
    val right by animateColorAsState(rightTarget, tween(900), label = "ribbonRight")
    val phase = remember { mutableFloatStateOf(0f) }
    // The wave's own loudness, followed frame by frame: quick to rise with a word, slower to fall so it breathes.
    val level = remember { mutableFloatStateOf(0f) }
    val liveNow by rememberUpdatedState(live)
    val amplitudeNow by rememberUpdatedState(amplitude)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        // Cancelled whenever the app leaves the screen, and started again with a fresh frame request on return.
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var last = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                val dt = ((now - last) / 1e9f).coerceIn(0f, 0.1f)
                // Read here so only the ribbon redraws on each frame, not the whole screen.
                val target = if (liveNow) amplitudeNow().let { if (it.isFinite()) it.coerceIn(0f, 1f) else 0f } else 0f
                val tau = if (target > level.floatValue) RISE_SECONDS else FALL_SECONDS
                level.floatValue += (target - level.floatValue) * (1f - exp(-dt / tau))
                // The flow speeds up with the voice, so a loud moment visibly surges.
                val pace = if (liveNow) 1f + level.floatValue * 1.5f else IDLE_FLOW
                phase.floatValue = (phase.floatValue + dt * TURN / FLOW_SECONDS * pace) % TURN
                last = now
            }
        }
    }
    val path = remember { Path() }
    Canvas(modifier) {
        val p = phase.floatValue
        val strength = level.floatValue
        // The pale page needs a stronger wash than the dark one.
        val boost = if (ActivePalette.current.dark) 1f else 1.7f
        val gradient = Brush.horizontalGradient(listOf(Color.Transparent, left, right, Color.Transparent))
        fun y(t: Float): Float = size.height * (0.5f +
            sin(t * 5.2f - p) * (0.07f + strength * 0.20f) +
            sin(t * 9f + p) * (0.02f + strength * 0.03f))
        fun width(t: Float): Float = size.height * (0.03f + strength * 0.03f) * sin(t * PI).toFloat()
        for (layer in LAYERS downTo 1) {
            val spread = layer / LAYERS.toFloat()
            path.reset()
            for (i in 0..SAMPLES) {
                val t = i / SAMPLES.toFloat()
                val py = y(t) - width(t) * spread * (1.2f + sin(t * 7f + p) * 0.65f) * 2.0f
                if (i == 0) path.moveTo(0f, py) else path.lineTo(size.width * t, py)
            }
            for (i in SAMPLES downTo 0) {
                val t = i / SAMPLES.toFloat()
                path.lineTo(size.width * t, y(t) + width(t) * spread * 0.65f)
            }
            path.close()
            drawPath(path, gradient, alpha = ((0.08f + (1f - spread) * 0.11f) * boost).coerceAtMost(1f))
        }
        path.reset()
        for (i in 0..SAMPLES) {
            val t = i / SAMPLES.toFloat()
            if (i == 0) path.moveTo(0f, y(t)) else path.lineTo(size.width * t, y(t))
        }
        drawPath(path, gradient, alpha = 0.85f, style = Stroke(width = 1.4f * density))
    }
}
