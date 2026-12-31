package com.phoneuse.overlay

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.phoneuse.app.AppGraph
import com.phoneuse.app.ControlSpeed
import com.phoneuse.app.ThemeMode
import com.phoneuse.assist.AssistVoiceActivity
import com.phoneuse.i18n.tr
import com.phoneuse.service.PhoneUseAccessibilityService
import com.phoneuse.ui.theme.AccentRuntime
import com.phoneuse.ui.theme.Buddy
import com.phoneuse.ui.theme.BuddyMood
import com.phoneuse.ui.theme.PhoneUseTheme
import com.phoneuse.ui.theme.PuIcons
import com.phoneuse.ui.theme.PuSans
import com.phoneuse.ui.theme.floating
import com.phoneuse.ui.theme.glowGradient
import com.phoneuse.ui.theme.isDark
import com.phoneuse.ui.theme.pu
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Persistent draggable floating Buddy bubble using TYPE_ACCESSIBILITY_OVERLAY (no extra overlay permission needed).
 * Tap to expand a compact mini-command sheet with voice, quick text prompt, execution speed pill, and pause/stop.
 */
class FloatingBubbleController(
    private val service: PhoneUseAccessibilityService,
    private val scope: CoroutineScope,
) {
    private val wm = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val main = Handler(Looper.getMainLooper())
    private val owner = OverlayLifecycleOwner()
    private val touchSlop = ViewConfiguration.get(service).scaledTouchSlop

    private var bubbleView: ComposeView? = null
    private var params: WindowManager.LayoutParams? = null
    private var expanded by mutableStateOf(false)
    private var shown = false

    fun show() {
        main.post {
            if (shown || !service.isConnectionLive()) return@post
            owner.resume()
            val dp = service.resources.displayMetrics.density
            val screenWidth = service.resources.displayMetrics.widthPixels
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = (screenWidth - (76 * dp).toInt()).coerceAtLeast(0)
                y = (220 * dp).toInt()
                title = "PhoneUse Floating Bubble"
            }

            val view = ComposeView(service).apply {
                setViewTreeLifecycleOwner(owner)
                setViewTreeViewModelStoreOwner(owner)
                setViewTreeSavedStateRegistryOwner(owner)
                setContent {
                    val mode by AppGraph.themeMode.collectAsState()
                    val speed by AppGraph.settings.controlSpeed.collectAsState(ControlSpeed.NORMAL)
                    val running by AppGraph.runner.running.collectAsState()
                    PhoneUseTheme(isDark(mode ?: ThemeMode.SYSTEM)) {
                        FloatingBubbleContent(
                            expanded = expanded,
                            speed = speed,
                            running = running,
                            onToggleExpand = { updateExpanded(!expanded) },
                            onVoice = {
                                updateExpanded(false)
                                runCatching {
                                    service.startActivity(
                                        Intent(service, AssistVoiceActivity::class.java)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                    )
                                }
                            },
                            onSendPrompt = { text ->
                                if (text.isNotBlank()) {
                                    updateExpanded(false)
                                    scope.launch(Dispatchers.Main) {
                                        AppGraph.runner.send(null, text, com.phoneuse.app.Source.ASSIST)
                                    }
                                }
                            },
                            onCycleSpeed = {
                                val next = when (speed) {
                                    ControlSpeed.FAST -> ControlSpeed.NORMAL
                                    ControlSpeed.NORMAL -> ControlSpeed.SLOW
                                    ControlSpeed.SLOW -> ControlSpeed.FAST
                                }
                                scope.launch { AppGraph.settings.setControlSpeed(next) }
                            },
                            onStop = { AppGraph.runner.stop() },
                            onDismissBubble = {
                                scope.launch { AppGraph.settings.setFloatingBubble(false) }
                                hide()
                            },
                        )
                    }
                }
            }

            attachDragListener(view, lp)
            try {
                wm.addView(view, lp)
                bubbleView = view
                params = lp
                shown = true
            } catch (e: RuntimeException) {
                Log.w(TAG, "could not add floating bubble", e)
            }
        }
    }

    fun hide() {
        main.post {
            if (!shown) return@post
            expanded = false
            bubbleView?.let { runCatching { wm.removeView(it) } }
            bubbleView = null
            params = null
            shown = false
            owner.destroy()
        }
    }

    fun destroy() = hide()

    private fun updateExpanded(value: Boolean) {
        expanded = value
        val lp = params ?: return
        val view = bubbleView ?: return
        lp.flags = if (value) {
            lp.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        } else {
            lp.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        runCatching { wm.updateViewLayout(view, lp) }
    }

    private fun attachDragListener(view: ComposeView, lp: WindowManager.LayoutParams) {
        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var dragging = false

        view.setOnTouchListener { _, event ->
            if (expanded) return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = lp.x
                    startY = lp.y
                    touchX = event.rawX
                    touchY = event.rawY
                    dragging = false
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - touchX
                    val dy = event.rawY - touchY
                    if (!dragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        dragging = true
                    }
                    if (dragging) {
                        lp.x = startX + dx.toInt()
                        lp.y = (startY + dy.toInt()).coerceAtLeast(0)
                        runCatching { wm.updateViewLayout(view, lp) }
                        true
                    } else {
                        false
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (dragging) {
                        val metrics = service.resources.displayMetrics
                        val margin = (12 * metrics.density).toInt()
                        val bubbleWidth = view.width.coerceAtLeast((56 * metrics.density).toInt())
                        val midX = lp.x + bubbleWidth / 2
                        lp.x = if (midX < metrics.widthPixels / 2) margin else (metrics.widthPixels - bubbleWidth - margin)
                        lp.y = lp.y.coerceIn(margin, (metrics.heightPixels - bubbleWidth - margin).coerceAtLeast(margin))
                        runCatching { wm.updateViewLayout(view, lp) }
                        true
                    } else {
                        false
                    }
                }
                else -> false
            }
        }
    }

    companion object {
        private const val TAG = "FloatingBubble"
    }
}

@Composable
private fun FloatingBubbleContent(
    expanded: Boolean,
    speed: ControlSpeed,
    running: Boolean,
    onToggleExpand: () -> Unit,
    onVoice: () -> Unit,
    onSendPrompt: (String) -> Unit,
    onCycleSpeed: () -> Unit,
    onStop: () -> Unit,
    onDismissBubble: () -> Unit,
) {
    val c = pu
    val accent by AccentRuntime.flow.collectAsState()
    val glowBrush = Brush.sweepGradient(accent.glowGradient())
    var prompt by remember { mutableStateOf("") }

    if (!expanded) {
        Box(
            Modifier
                .size(58.dp)
                .floating(CircleShape, strong = true)
                .clip(CircleShape)
                .background(c.surface)
                .border(2.5.dp, glowBrush, CircleShape)
                .clickable(onClick = onToggleExpand),
            contentAlignment = Alignment.Center,
        ) {
            Buddy(
                size = 34.dp,
                mood = if (running) BuddyMood.WORKING else BuddyMood.IDLE,
            )
        }
        return
    }

    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier
            .widthIn(min = 260.dp, max = 310.dp)
            .floating(shape, strong = true)
            .clip(shape)
            .background(c.surface)
            .border(1.5.dp, Brush.linearGradient(accent.glowGradient()), shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Buddy(size = 24.dp, mood = if (running) BuddyMood.WORKING else BuddyMood.IDLE)
                Text(
                    tr("Quick Assistant", "빠른 어시스턴트"),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.text,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                // Speed cycle pill (Fast / Medium / Slow)
                val speedText = when (speed) {
                    ControlSpeed.FAST -> tr("Fast", "빠르게")
                    ControlSpeed.NORMAL -> tr("Medium", "보통")
                    ControlSpeed.SLOW -> tr("Slow", "천천히")
                }
                Box(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.accentSoft)
                        .border(1.dp, c.accentBorder, RoundedCornerShape(10.dp))
                        .clickable(onClick = onCycleSpeed)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(speedText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = c.accentText)
                }
                Icon(
                    PuIcons.Close,
                    contentDescription = tr("Collapse", "접기"),
                    tint = c.textSub,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onToggleExpand)
                        .padding(2.dp),
                )
            }
        }

        // Quick text prompt input row
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(c.bubble)
                .border(1.dp, c.inputBorder, RoundedCornerShape(14.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                if (prompt.isEmpty()) {
                    Text(tr("Ask or instruct…", "무엇이든 말해보세요…"), fontSize = 13.sp, color = c.textSub)
                }
                BasicTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    singleLine = true,
                    textStyle = TextStyle(fontFamily = PuSans, fontSize = 13.sp, color = c.text),
                    cursorBrush = SolidColor(c.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        val t = prompt.trim()
                        if (t.isNotEmpty()) {
                            prompt = ""
                            onSendPrompt(t)
                        }
                    }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.width(6.dp))
            Icon(
                PuIcons.Plane,
                contentDescription = tr("Send", "보내기"),
                tint = if (prompt.isNotBlank()) c.accentText else c.textSub,
                modifier = Modifier
                    .size(22.dp)
                    .clickable(enabled = prompt.isNotBlank()) {
                        val t = prompt.trim()
                        prompt = ""
                        onSendPrompt(t)
                    },
            )
        }

        // Action row: Voice, Pause/Stop (if running), Hide bubble
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.primary)
                    .clickable(onClick = onVoice)
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(PuIcons.Mic, null, tint = c.onPrimary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(tr("Voice", "음성"), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = c.onPrimary)
            }
            if (running) {
                Row(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.dangerSoft)
                        .border(1.dp, c.dangerBorder, RoundedCornerShape(12.dp))
                        .clickable(onClick = onStop)
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(PuIcons.Close, null, tint = c.danger, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(tr("Stop", "중지"), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = c.danger)
                }
            } else {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.bubble)
                        .clickable(onClick = onDismissBubble)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tr("Hide", "숨기기"), fontSize = 12.sp, color = c.textSub)
                }
            }
        }
    }
}
