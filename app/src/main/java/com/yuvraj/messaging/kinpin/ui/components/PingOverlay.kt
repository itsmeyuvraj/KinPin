package com.yuvraj.messaging.kinpin.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yuvraj.messaging.kinpin.ui.theme.KinPinPingRed
import kotlinx.coroutines.launch

/**
 * Classic BBM-style animated PING!!! radar ripple overlay.
 */
@Composable
fun PingRippleOverlay(
    visible: Boolean,
    senderName: String,
    modifier: Modifier = Modifier
) {
    val ripple1 = remember { Animatable(0f) }
    val ripple2 = remember { Animatable(0f) }
    val ripple3 = remember { Animatable(0f) }

    LaunchedEffect(visible) {
        if (visible) {
            ripple1.snapTo(0f)
            ripple2.snapTo(0f)
            ripple3.snapTo(0f)
            launch { ripple1.animateTo(1f, tween(900)) }
            launch {
                kotlinx.coroutines.delay(150)
                ripple2.animateTo(1f, tween(900))
            }
            launch {
                kotlinx.coroutines.delay(300)
                ripple3.animateTo(1f, tween(900))
            }
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.8f),
        exit = fadeOut(tween(350)) + scaleOut(targetScale = 1.15f),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(KinPinPingRed.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxR = size.minDimension * 0.72f
                listOf(ripple1.value, ripple2.value, ripple3.value).forEach { progress ->
                    if (progress > 0f && progress < 1f) {
                        drawCircle(
                            color = KinPinPingRed.copy(alpha = (1f - progress) * 0.75f),
                            radius = maxR * progress,
                            center = center,
                            style = Stroke(width = 8f * (1f - progress) + 2f)
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = KinPinPingRed,
                shadowElevation = 4.dp
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 32.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "PING!!!",
                        color = Color.White,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 3.sp
                    )
                    Text(
                        text = "from $senderName",
                        color = Color.White.copy(alpha = 0.9f),
                        style = MaterialTheme.typography.titleSmall
                    )
                }
            }
        }
    }
}
