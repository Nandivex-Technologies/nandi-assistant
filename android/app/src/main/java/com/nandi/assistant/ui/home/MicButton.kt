package com.nandi.assistant.ui.home

import com.nandi.assistant.ui.icons.NandiIcons
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.nandi.assistant.voice.session.VoiceState

/**
 * The round mic button at the bottom of the home page: a gradient that follows the voice ribbon's
 * colours for the current state, a pulse ring while listening, a spinner while connecting.
 */
@Composable
fun MicButton(voiceState: VoiceState, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val active = voiceState != VoiceState.IDLE && voiceState != VoiceState.ERROR
    val (ribbonLeft, ribbonRight) = ribbonColors(voiceState)
    val gradientLeft by animateColorAsState(ribbonLeft, tween(900), label = "micGradientLeft")
    val gradientRight by animateColorAsState(ribbonRight, tween(900), label = "micGradientRight")

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(if (pressed) 0.9f else 1f, tween(120), label = "micPressScale")

    Box(modifier = modifier.size(72.dp), contentAlignment = Alignment.Center) {
        if (voiceState == VoiceState.LISTENING) PulseRing(gradientLeft)
        FloatingActionButton(
            onClick = onClick,
            modifier = Modifier
                .size(60.dp)
                .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
                .background(Brush.linearGradient(listOf(gradientLeft, gradientRight)), CircleShape),
            shape = CircleShape,
            containerColor = Color.Transparent,
            contentColor = Color.White,
            elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
            interactionSource = interactionSource
        ) {
            if (voiceState == VoiceState.CONNECTING || voiceState == VoiceState.RESETTING) {
                CircularProgressIndicator(modifier = Modifier.size(32.dp), color = Color.White, strokeWidth = 3.dp)
            } else {
                Icon(
                    imageVector = if (active) NandiIcons.Stop else NandiIcons.Mic,
                    contentDescription = if (active) "Stop talking to the assistant" else "Start talking to the assistant",
                    modifier = Modifier.size(32.dp)
                )
            }
        }
    }
}

@Composable
private fun PulseRing(color: Color) {
    val transition = rememberInfiniteTransition(label = "micPulse")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Restart),
        label = "micPulseProgress"
    )
    Canvas(modifier = Modifier.size(72.dp)) {
        val radius = (size.minDimension / 2f) * (0.72f + progress * 0.28f)
        drawCircle(color.copy(alpha = (1f - progress) * 0.5f), radius, Offset(size.width / 2f, size.height / 2f))
    }
}
