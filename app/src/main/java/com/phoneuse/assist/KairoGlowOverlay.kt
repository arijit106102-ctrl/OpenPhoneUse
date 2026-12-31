package com.phoneuse.assist

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoneuse.i18n.tr
import com.phoneuse.ui.theme.PuIcons
import com.phoneuse.ui.voice.VoiceInput

/**
 * Gemini-style bottom glowing KAIRO Assistant Overlay sheet shown when "Hey Kairo"
 * is detected or the system ASSIST trigger invokes KAIRO.
 */
@Composable
fun KairoGlowOverlay(
    voice: VoiceInput,
    onDismiss: () -> Unit,
) {
    LaunchedEffect(Unit) { if (!voice.state.active) voice.toggle() }

    val transition = rememberInfiniteTransition(label = "kairoGlow")
    val pulse by transition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "glowPulse",
    )

    val glowBrush = Brush.horizontalGradient(
        colors = listOf(
            Color(0xFF00E5FF).copy(alpha = pulse),
            Color(0xFF6366F1).copy(alpha = pulse),
            Color(0xFFA855F7).copy(alpha = pulse),
            Color(0xFF00E5FF).copy(alpha = pulse),
        ),
    )

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.35f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 14.dp)
                .clip(RoundedCornerShape(28.dp))
                .border(width = 2.5.dp, brush = glowBrush, shape = RoundedCornerShape(28.dp))
                .background(Color(0xF210131C))
                .clickable(enabled = false) {}
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(glowBrush)
                        .clickable(role = Role.Button) { voice.toggle() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(PuIcons.Mic, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        tr("KAIRO · Listening", "KAIRO · 듣는 중"),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Text(
                        voice.state.error?.message
                            ?: voice.state.partial.ifBlank { tr("How can I help?", "무엇을 도와드릴까요?") },
                        fontSize = 13.5.sp,
                        color = Color(0xFFD1D5DB),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                        .clickable(role = Role.Button, onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(PuIcons.Close, contentDescription = tr("Dismiss", "닫기"), tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }
            // Subtle bottom luminous bar.
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(glowBrush),
            )
        }
    }
}
