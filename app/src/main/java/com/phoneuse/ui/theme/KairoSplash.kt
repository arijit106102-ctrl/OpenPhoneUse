package com.phoneuse.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoneuse.R
import com.phoneuse.service.SettleSpeed
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Reusable in-app KAIRO emblem rendered from drawable-nodpi/kairo_logo.png. */
@Composable
fun KairoLogo(
    size: Dp,
    modifier: Modifier = Modifier,
    contentDescription: String? = "KAIRO",
) {
    Image(
        painter = painterResource(id = R.drawable.kairo_logo),
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(CircleShape),
    )
}

/**
 * Brief animated splash screen on pitch-black (#000000) shown once at launch.
 * Automatically dismisses after ~1.1s (or immediately on tap) and skips heavy motion in Slow mode.
 */
@Composable
fun KairoSplashScreen(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scale = remember { Animatable(if (SettleSpeed.reducedMotion) 1f else 0.78f) }
    val alpha = remember { Animatable(if (SettleSpeed.reducedMotion) 1f else 0f) }
    val glowAlpha = remember { Animatable(if (SettleSpeed.reducedMotion) 0.35f else 0f) }
    val fadeOut = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        if (SettleSpeed.reducedMotion) {
            delay(450L)
            onFinished()
            return@LaunchedEffect
        }
        launch {
            alpha.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
        }
        launch {
            scale.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
        }
        launch {
            glowAlpha.animateTo(0.6f, tween(550, easing = FastOutSlowInEasing))
        }
        delay(850L)
        fadeOut.animateTo(0f, tween(260, easing = FastOutSlowInEasing))
        onFinished()
    }

    Box(
        modifier
            .fillMaxSize()
            .alpha(fadeOut.value)
            .background(Color(0xFF000000))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFinished,
            ),
        contentAlignment = Alignment.Center,
    ) {
        // Subtle radial ambient aura behind the emblem
        Box(
            Modifier
                .size(280.dp)
                .alpha(glowAlpha.value)
                .background(
                    Brush.radialGradient(
                        listOf(
                            Color(0xFF22D3EE).copy(alpha = 0.28f),
                            Color(0xFF8B5CF6).copy(alpha = 0.16f),
                            Color.Transparent,
                        ),
                    ),
                    shape = CircleShape,
                ),
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .scale(scale.value)
                .alpha(alpha.value),
        ) {
            KairoLogo(size = 148.dp)
            Spacer(Modifier.height(22.dp))
            Text(
                text = "KAIRO",
                color = Color(0xFFF4F4F6),
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 7.sp,
            )
        }
    }
}
