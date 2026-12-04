package com.nandi.assistant.ui.home

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.nandi.assistant.ui.theme.NandiBackground
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

private val GradientBottom = Color(0xFFCFC1EA)
private val GLOW_COLORS = listOf(Color(0x70B596F2), Color(0x60A3B8EE), Color(0x60E2ACD9))

private const val DRIFT_MS = 18_000

/** The drift is slow, so 30 steps a second look the same as every frame and cost half as much. */
private const val DRIFT_STEPS = DRIFT_MS * 30 / 1000

private const val TURN = (2 * PI).toFloat()

/** One soft pool of colour and the closed path it wanders along, in fractions of the page. */
private class Glow(val x: Float, val y: Float, val reachX: Float, val reachY: Float, val offset: Float, val speed: Int)

private val GLOWS = listOf(
    Glow(0.15f, 0.18f, 0.35f, 0.14f, 0f, 1),
    Glow(0.90f, 0.52f, 0.30f, 0.24f, 2.1f, -1),
    Glow(0.35f, 0.92f, 0.45f, 0.12f, 4.2f, 2)
)

/** The page behind the whole app: a violet gradient with three pools of colour drifting slowly across it. */
@Composable
fun AppBackground(modifier: Modifier = Modifier.fillMaxSize()) {
    val motion = rememberInfiniteTransition(label = "background")
    val phase = motion.animateFloat(0f, TURN, infiniteRepeatable(tween(DRIFT_MS, easing = LinearEasing)), label = "drift")
    // Read in the draw phase, and only when the stepped value changes, so no screen recomposes for the background.
    val step = remember(phase) { derivedStateOf { floor(phase.value / TURN * DRIFT_STEPS) * TURN / DRIFT_STEPS } }
    Canvas(modifier) {
        val p = step.value
        drawRect(Brush.verticalGradient(listOf(NandiBackground, GradientBottom)))
        val radius = size.maxDimension * 0.48f
        GLOWS.forEachIndexed { index, glow ->
            val color = GLOW_COLORS[index]
            val angle = p * glow.speed + glow.offset
            val centre = Offset(size.width * (glow.x + cos(angle) * glow.reachX), size.height * (glow.y + sin(angle) * glow.reachY))
            drawCircle(Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), centre, radius), radius, centre)
        }
    }
}
