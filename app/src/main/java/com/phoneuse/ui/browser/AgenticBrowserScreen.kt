package com.phoneuse.ui.browser

import android.annotation.SuppressLint
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.phoneuse.i18n.tr
import com.phoneuse.ui.theme.PuIcons
import com.phoneuse.ui.theme.PuSans
import com.phoneuse.ui.theme.ScreenBar
import com.phoneuse.ui.theme.pu
import kotlinx.coroutines.launch

/**
 * In-app AI Agentic WebView Browser with live DOM inspection, click-by-selector/index,
 * and type-into-element controls wired through [BrowserAgentBridge].
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AgenticBrowserScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    initialUrl: String = "https://www.google.com",
) {
    val c = pu
    val scope = rememberCoroutineScope()
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var urlInput by remember { mutableStateOf(initialUrl) }
    var progress by remember { mutableIntStateOf(100) }
    var showAgentPanel by remember { mutableStateOf(false) }
    var selectorInput by remember { mutableStateOf("0") }
    var typeInput by remember { mutableStateOf("") }
    var domOutput by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        onDispose {
            BrowserAgentBridge.attach(null)
            webViewRef?.destroy()
        }
    }

    fun navigate() {
        val target = BrowserAgentBridge.normalizeUrl(urlInput)
        urlInput = target
        BrowserAgentBridge.updateUrl(target)
        webViewRef?.loadUrl(target)
    }

    Column(modifier.fillMaxSize().background(c.bg)) {
        ScreenBar(tr("AI Browser", "AI 브라우저"), onBack)

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(c.sunken).padding(horizontal = 12.dp, vertical = 9.dp),
            ) {
                BasicTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    singleLine = true,
                    textStyle = TextStyle(fontFamily = PuSans, fontSize = 13.5.sp, color = c.text),
                    cursorBrush = SolidColor(c.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { navigate() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            SmallChip(tr("Go", "이동")) { navigate() }
            SmallChip(if (showAgentPanel) tr("Hide DOM", "DOM 닫기") else tr("DOM Tools", "DOM 도구")) {
                showAgentPanel = !showAgentPanel
            }
        }

        if (progress in 1..99) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier.fillMaxWidth(),
                color = c.accent,
            )
        }

        AndroidView(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            progress = newProgress
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            if (url != null) {
                                urlInput = url
                                BrowserAgentBridge.updateUrl(url)
                            }
                        }
                    }
                    loadUrl(BrowserAgentBridge.normalizeUrl(initialUrl))
                    webViewRef = this
                    BrowserAgentBridge.attach(this)
                }
            },
        )

        if (showAgentPanel) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(c.surface)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    SmallChip(tr("← Back", "← 뒤로")) { webViewRef?.goBack() }
                    SmallChip(tr("Reload", "새로고침")) { webViewRef?.reload() }
                    SmallChip(tr("Inspect DOM", "DOM 분석")) {
                        scope.launch {
                            domOutput = BrowserAgentBridge.inspectDom(webViewRef)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.weight(0.42f).clip(RoundedCornerShape(8.dp)).background(c.sunken).padding(horizontal = 8.dp, vertical = 7.dp),
                    ) {
                        if (selectorInput.isEmpty()) Text(tr("Index or CSS", "인덱스/CSS"), fontSize = 12.sp, color = c.textSub)
                        BasicTextField(
                            value = selectorInput,
                            onValueChange = { selectorInput = it },
                            singleLine = true,
                            textStyle = TextStyle(fontFamily = PuSans, fontSize = 12.5.sp, color = c.text),
                            cursorBrush = SolidColor(c.accent),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Box(
                        Modifier.weight(0.58f).clip(RoundedCornerShape(8.dp)).background(c.sunken).padding(horizontal = 8.dp, vertical = 7.dp),
                    ) {
                        if (typeInput.isEmpty()) Text(tr("Text to type", "입력할 텍스트"), fontSize = 12.sp, color = c.textSub)
                        BasicTextField(
                            value = typeInput,
                            onValueChange = { typeInput = it },
                            singleLine = true,
                            textStyle = TextStyle(fontFamily = PuSans, fontSize = 12.5.sp, color = c.text),
                            cursorBrush = SolidColor(c.accent),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallChip(tr("Click element", "요소 클릭")) {
                        scope.launch {
                            domOutput = BrowserAgentBridge.clickElement(selectorInput, webViewRef)
                        }
                    }
                    SmallChip(tr("Type text", "텍스트 입력")) {
                        scope.launch {
                            domOutput = BrowserAgentBridge.typeText(selectorInput, typeInput, webViewRef)
                        }
                    }
                }
                if (domOutput.isNotEmpty()) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 150.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.sunken)
                            .verticalScroll(rememberScrollState())
                            .padding(8.dp),
                    ) {
                        Text(domOutput, fontSize = 11.sp, lineHeight = 15.sp, color = c.text2)
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallChip(label: String, onClick: () -> Unit) {
    val c = pu
    Box(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(c.accentSoft)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.accentText)
    }
}
