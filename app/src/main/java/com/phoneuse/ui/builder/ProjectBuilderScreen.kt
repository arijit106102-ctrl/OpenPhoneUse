package com.phoneuse.ui.builder

import android.annotation.SuppressLint
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.phoneuse.i18n.tr
import com.phoneuse.ui.theme.PuSans
import com.phoneuse.ui.theme.ScreenBar
import com.phoneuse.ui.theme.pu

enum class BuilderTemplate(val label: String) {
    MINI_GAME("HTML5 Game"),
    WEBSITE("Landing Page"),
    CALCULATOR("Mini-App"),
    BLANK("Blank HTML"),
}

/**
 * In-app Project Builder with a built-in WebView Live Preview so users can generate,
 * edit, and play/test HTML5 games, websites, and mini-apps directly inside KAIRO.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ProjectBuilderScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = pu
    var template by remember { mutableStateOf(BuilderTemplate.MINI_GAME) }
    var code by remember { mutableStateOf(templateHtml(BuilderTemplate.MINI_GAME)) }
    var previewMode by remember { mutableStateOf(true) }
    var renderKey by remember { mutableStateOf(0) }
    var prompt by remember { mutableStateOf("") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose { webViewRef?.destroy() }
    }

    Column(modifier.fillMaxSize().background(c.bg)) {
        ScreenBar(tr("Project Builder", "프로젝트 빌더"), onBack)

        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BuilderTemplate.entries.forEach { t ->
                val selected = t == template
                Box(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) c.primary else c.sunken)
                        .clickable(role = Role.Button) {
                            template = t
                            code = templateHtml(t, prompt)
                            renderKey++
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text(t.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (selected) c.onPrimary else c.text)
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(c.sunken).padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                if (prompt.isEmpty()) Text(tr("Title / prompt for template", "제목 또는 아이디어"), fontSize = 12.5.sp, color = c.textSub)
                BasicTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    singleLine = true,
                    textStyle = TextStyle(fontFamily = PuSans, fontSize = 13.sp, color = c.text),
                    cursorBrush = SolidColor(c.accent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            BuilderChip(tr("Generate", "생성")) {
                code = templateHtml(template, prompt)
                previewMode = true
                renderKey++
            }
            BuilderChip(if (previewMode) tr("Code", "코드") else tr("Preview", "미리보기")) {
                previewMode = !previewMode
                if (previewMode) renderKey++
            }
        }

        if (previewMode) {
            AndroidView(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(top = 6.dp),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        webChromeClient = WebChromeClient()
                        webViewClient = WebViewClient()
                        webViewRef = this
                        loadDataWithBaseURL("https://kairo.local/", code, "text/html", "UTF-8", null)
                    }
                },
                update = { view ->
                    // Reload when renderKey changes.
                    if (view.tag != renderKey) {
                        view.tag = renderKey
                        view.loadDataWithBaseURL("https://kairo.local/", code, "text/html", "UTF-8", null)
                    }
                },
            )
        } else {
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(12.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.sunken)
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
            ) {
                BasicTextField(
                    value = code,
                    onValueChange = { code = it },
                    textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.5.sp, lineHeight = 16.sp, color = c.text),
                    cursorBrush = SolidColor(c.accent),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 320.dp),
                )
            }
        }
    }
}

@Composable
private fun BuilderChip(label: String, onClick: () -> Unit) {
    val c = pu
    Box(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(c.accentSoft)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 7.dp),
    ) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.accentText)
    }
}

internal fun templateHtml(template: BuilderTemplate, customTitle: String = ""): String {
    val title = customTitle.trim().ifEmpty { template.label }
    val safeTitle = title.replace("<", "&lt;").replace(">", "&gt;")
    return when (template) {
        BuilderTemplate.MINI_GAME -> """
            <!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
            <style>body{margin:0;background:#0b1020;color:#fff;font-family:system-ui;text-align:center}
            canvas{display:block;margin:12px auto;background:#131b33;border-radius:16px;border:1px solid #2b3a67}
            button{background:#00e5ff;color:#08101c;border:0;padding:10px 18px;border-radius:12px;font-weight:700}</style></head>
            <body><h3>$safeTitle</h3><div>Score: <span id="s">0</span></div>
            <canvas id="c" width="320" height="360"></canvas>
            <button onclick="reset()">Restart</button>
            <script>
            const c=document.getElementById('c'),g=c.getContext('2d'),sEl=document.getElementById('s');
            let px=160,bx=160,by=20,vy=3.2,score=0;
            function reset(){bx=Math.random()*280+20;by=20;score=0;sEl.textContent=score;}
            c.addEventListener('pointermove',e=>{const r=c.getBoundingClientRect();px=e.clientX-r.left;});
            c.addEventListener('touchmove',e=>{const r=c.getBoundingClientRect();px=e.touches[0].clientX-r.left;e.preventDefault();},{passive:false});
            function loop(){g.clearRect(0,0,c.width,c.height);by+=vy;
            if(by>325&&Math.abs(bx-px)<45){score++;sEl.textContent=score;by=16;bx=Math.random()*280+20;}
            if(by>360){reset();}
            g.fillStyle='#00e5ff';g.beginPath();g.arc(bx,by,12,0,Math.PI*2);g.fill();
            g.fillStyle='#818cf8';g.fillRect(px-38,332,76,12);
            requestAnimationFrame(loop);}loop();
            </script></body></html>
        """.trimIndent()
        BuilderTemplate.WEBSITE -> """
            <!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
            <style>body{margin:0;font-family:system-ui;background:#0f172a;color:#f8fafc;padding:28px}
            .card{background:#1e293b;border-radius:18px;padding:22px;margin-top:16px}
            .btn{display:inline-block;margin-top:14px;background:#6366f1;color:#fff;padding:10px 18px;border-radius:12px;text-decoration:none}</style></head>
            <body><h1>$safeTitle</h1><p>Built live inside KAIRO Project Builder.</p>
            <div class="card"><h3>Fast. Responsive. Local.</h3><p>Edit the HTML/CSS/JS tab to customize this page instantly.</p>
            <a class="btn" href="#" onclick="alert('Hello from KAIRO!');return false;">Launch Action</a></div></body></html>
        """.trimIndent()
        BuilderTemplate.CALCULATOR -> """
            <!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
            <style>body{font-family:system-ui;background:#0b1020;color:#fff;padding:24px;text-align:center}
            input{width:42%;padding:10px;border-radius:10px;border:0;margin:6px;font-size:16px}
            button{background:#00e5ff;color:#08101c;border:0;padding:10px 16px;border-radius:10px;font-weight:700;margin:4px}</style></head>
            <body><h3>$safeTitle</h3><input id="a" type="number" value="12"><input id="b" type="number" value="8"><br>
            <button onclick="calc('+')">+</button><button onclick="calc('-')">-</button>
            <button onclick="calc('*')">×</button><button onclick="calc('/')">÷</button>
            <h2 id="out">= 20</h2><script>
            function calc(op){const a=+document.getElementById('a').value,b=+document.getElementById('b').value;
            const r=op==='+'?a+b:op==='-'?a-b:op==='*'?a*b:(b?a/b:'∞');document.getElementById('out').textContent='= '+r;}
            </script></body></html>
        """.trimIndent()
        BuilderTemplate.BLANK -> """
            <!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1"></head>
            <body style="font-family:system-ui;padding:24px"><h2>$safeTitle</h2><p>Start editing in Code mode.</p></body></html>
        """.trimIndent()
    }
}
