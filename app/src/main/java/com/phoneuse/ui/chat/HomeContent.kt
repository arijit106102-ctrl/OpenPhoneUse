package com.phoneuse.ui.chat

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoneuse.i18n.tr
import com.phoneuse.ui.theme.IconTile
import com.phoneuse.ui.theme.Panel
import com.phoneuse.ui.theme.PanelDivider
import com.phoneuse.ui.theme.PuIcons
import com.phoneuse.ui.theme.pu

/** What still has to be set up before the agent can work; null entries are done. */
data class SetupNeeds(val account: Boolean = false, val accessibility: Boolean = false) {
    val any: Boolean get() = account || accessibility
}

/** A new chat before its first message: the agent (drawn by [AgentPresence]), one line, and what is left to set up. */
@Composable
fun HomeContent(
    setup: SetupNeeds,
    onSetupAccount: () -> Unit,
    onSetupAccessibility: () -> Unit,
    /** Where the agent ends, from the top of this pane. */
    below: Dp,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = below + 22.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            tr("What should I do for you?", "무엇을 해 드릴까요?"),
            Modifier.semantics { heading() },
            fontSize = 27.sp,
            lineHeight = 36.sp,
            letterSpacing = (-0.7).sp,
            fontWeight = FontWeight.Bold,
            color = pu.text,
            textAlign = TextAlign.Center,
        )
        if (setup.any) {
            Spacer(Modifier.height(28.dp))
            Panel(Modifier.widthIn(max = 420.dp)) {
                Text(
                    tr("Before we start", "시작하기 전에"),
                    Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp),
                    fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = pu.textSub,
                )
                if (setup.account) SetupRow(PuIcons.Spark, tr("Connect your AI account", "AI 계정 연결하기"), tr("ChatGPT or an API key", "ChatGPT 또는 API 키"), onSetupAccount)
                if (setup.account && setup.accessibility) PanelDivider(start = 68.dp)
                if (setup.accessibility) SetupRow(PuIcons.Hand, tr("Let me use the screen", "화면 조작 허용하기"), tr("Turn on the accessibility service", "접근성 서비스를 켜 주세요"), onSetupAccessibility)
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun SetupRow(icon: ImageVector, title: String, sub: String, onClick: () -> Unit) {
    val c = pu
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon, c.accentText, c.accentSoft)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = c.text)
            Text(sub, fontSize = 13.5.sp, lineHeight = 19.sp, color = c.textSub)
        }
        Icon(PuIcons.ChevronRight, null, tint = c.textSub, modifier = Modifier.size(18.dp))
    }
}

/** Home screen presentation mode selected by the top [Orb | Chat] pill switcher. */
enum class HomeMode { ORB, CHAT }

/** Compact floating pill switcher [Orb | Chat] centered in the Home top bar. */
@Composable
fun HomeModePill(
    selected: HomeMode,
    onSelect: (HomeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = pu
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(c.segmentBg)
            .border(1.dp, c.line, CircleShape)
            .padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for ((mode, label) in listOf(HomeMode.ORB to tr("Orb", "오브"), HomeMode.CHAT to tr("Chat", "채팅"))) {
            val active = mode == selected
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(if (active) c.segmentOn else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(mode) }
                    .padding(horizontal = 16.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    fontSize = 13.5.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (active) c.text else c.textSub,
                )
            }
        }
    }
}

/** Luminous KAIRO Orb home surface using the attached KAIRO emblem and ambient glow. */
@Composable
fun KairoOrbHome(
    setup: SetupNeeds,
    onSetupAccount: () -> Unit,
    onSetupAccessibility: () -> Unit,
    onVoiceTap: (() -> Unit)?,
    mood: com.phoneuse.ui.theme.BuddyMood,
    level: Float,
    topInset: Dp,
    modifier: Modifier = Modifier,
) {
    val c = pu
    val pulse = if (com.phoneuse.service.SettleSpeed.reducedMotion) 1f else {
        val transition = rememberInfiniteTransition(label = "kairoOrb")
        transition.animateFloat(
            initialValue = 0.94f,
            targetValue = 1.06f,
            animationSpec = infiniteRepeatable(tween(2400), RepeatMode.Reverse),
            label = "orbPulse",
        ).value
    }
    val dynamicScale = (pulse + (level * 0.14f)).coerceIn(0.92f, 1.22f)

    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, top = topInset + 28.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(12.dp))
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(240.dp)
                .clickable(enabled = onVoiceTap != null, role = Role.Button) { onVoiceTap?.invoke() },
        ) {
            Box(
                Modifier
                    .size(228.dp)
                    .scale(dynamicScale)
                    .background(
                        Brush.radialGradient(
                            listOf(
                                c.glowCyan.copy(alpha = if (c.dark) 0.30f else 0.20f),
                                c.glowIndigo.copy(alpha = if (c.dark) 0.20f else 0.12f),
                                Color.Transparent,
                            ),
                        ),
                        shape = CircleShape,
                    ),
            )
            com.phoneuse.ui.theme.KairoLogo(
                size = 164.dp,
                modifier = Modifier.scale(1f + level * 0.08f),
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = "KAIRO",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 5.sp,
            color = c.text,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = when (mood) {
                com.phoneuse.ui.theme.BuddyMood.LISTENING -> tr("Listening…", "듣고 있어요…")
                com.phoneuse.ui.theme.BuddyMood.THINKING -> tr("Thinking…", "생각 중…")
                com.phoneuse.ui.theme.BuddyMood.WORKING -> tr("Working on it…", "작업 중…")
                else -> tr("Hi! Ask me anything in English, বাংলা or हिन्दी", "무엇이든 편하게 말 걸어 주세요")
            },
            fontSize = 14.5.sp,
            lineHeight = 20.sp,
            color = c.textSub,
            textAlign = TextAlign.Center,
        )
        if (setup.any) {
            Spacer(Modifier.height(26.dp))
            Panel(Modifier.widthIn(max = 420.dp)) {
                Text(
                    tr("Before we start", "시작하기 전에"),
                    Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp),
                    fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = c.textSub,
                )
                if (setup.account) SetupRow(PuIcons.Spark, tr("Connect your AI account", "AI 계정 연결하기"), tr("ChatGPT or an API key", "ChatGPT 또는 API 키"), onSetupAccount)
                if (setup.account && setup.accessibility) PanelDivider(start = 68.dp)
                if (setup.accessibility) SetupRow(PuIcons.Hand, tr("Let me use the screen", "화면 조작 허용하기"), tr("Turn on the accessibility service", "접근성 서비스를 켜 주세요"), onSetupAccessibility)
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}
