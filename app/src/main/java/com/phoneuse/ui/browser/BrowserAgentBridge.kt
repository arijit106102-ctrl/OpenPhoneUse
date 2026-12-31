package com.phoneuse.ui.browser

import android.webkit.WebView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import kotlin.coroutines.resume

/**
 * Bridge exposing DOM inspection, element clicking, and text input tools on an embedded [WebView]
 * so both the user and the AI agent can inspect and automate web pages safely inside the app.
 */
object BrowserAgentBridge {
    @Volatile
    private var activeWebView: WebView? = null

    private val _lastUrl = MutableStateFlow("https://www.google.com")
    val lastUrl: StateFlow<String> = _lastUrl.asStateFlow()

    private val _lastDom = MutableStateFlow("")
    val lastDom: StateFlow<String> = _lastDom.asStateFlow()

    fun attach(webView: WebView?) {
        activeWebView = webView
    }

    fun updateUrl(url: String) {
        if (url.isNotBlank()) _lastUrl.value = url
    }

    fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "https://www.google.com"
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else if (trimmed.contains('.') && !trimmed.contains(' ')) {
            "https://$trimmed"
        } else {
            "https://www.google.com/search?q=${java.net.URLEncoder.encode(trimmed, "UTF-8")}"
        }
    }

    /** JavaScript snippet returning a compact JSON summary of interactive DOM elements and visible text. */
    const val INSPECT_DOM_JS = """
        (function() {
            var els = Array.from(document.querySelectorAll('a, button, input, textarea, select, [role="button"]'));
            var items = els.slice(0, 60).map(function(el, i) {
                el.setAttribute('data-kairo-idx', String(i));
                var rect = el.getBoundingClientRect();
                var label = (el.innerText || el.value || el.getAttribute('aria-label') || el.getAttribute('placeholder') || el.getAttribute('name') || '').trim().slice(0, 80);
                return {
                    idx: i,
                    tag: el.tagName.toLowerCase(),
                    type: el.getAttribute('type') || '',
                    label: label,
                    href: el.getAttribute('href') || '',
                    visible: rect.width > 0 && rect.height > 0
                };
            });
            return JSON.stringify({
                title: document.title || '',
                url: location.href,
                textExcerpt: (document.body && document.body.innerText || '').trim().slice(0, 1200),
                elements: items
            });
        })();
    """

    fun jsQuote(value: String): String = buildString(value.length + 2) {
        append('"')
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
        append('"')
    }

    fun buildClickJs(selectorOrIndex: String): String {
        val trimmed = selectorOrIndex.trim()
        val quoted = jsQuote(trimmed)
        return """
            (function() {
                var target = null;
                var q = $quoted;
                if (/^\d+$/.test(q)) {
                    target = document.querySelector('[data-kairo-idx="' + q + '"]');
                }
                if (!target) {
                    try { target = document.querySelector(q); } catch (e) {}
                }
                if (!target) return JSON.stringify({ ok: false, error: 'Element not found: ' + q });
                target.scrollIntoView({ block: 'center', behavior: 'instant' });
                target.click();
                return JSON.stringify({ ok: true, tag: target.tagName.toLowerCase(), text: (target.innerText || target.value || '').slice(0, 60) });
            })();
        """
    }

    fun buildTypeJs(selectorOrIndex: String, text: String): String {
        val quotedSel = jsQuote(selectorOrIndex.trim())
        val quotedText = jsQuote(text)
        return """
            (function() {
                var target = null;
                var q = $quotedSel;
                if (/^\d+$/.test(q)) {
                    target = document.querySelector('[data-kairo-idx="' + q + '"]');
                }
                if (!target) {
                    try { target = document.querySelector(q); } catch (e) {}
                }
                if (!target) return JSON.stringify({ ok: false, error: 'Input not found: ' + q });
                target.focus();
                var proto = target.tagName.toLowerCase() === 'textarea' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
                var setter = Object.getOwnPropertyDescriptor(proto, 'value');
                if (setter && setter.set) {
                    setter.set.call(target, $quotedText);
                } else {
                    target.value = $quotedText;
                }
                target.dispatchEvent(new Event('input', { bubbles: true }));
                target.dispatchEvent(new Event('change', { bubbles: true }));
                return JSON.stringify({ ok: true, tag: target.tagName.toLowerCase(), length: ($quotedText).length });
            })();
        """
    }

    suspend fun inspectDom(webView: WebView? = activeWebView): String {
        val result = eval(webView, INSPECT_DOM_JS)
        val unescaped = unescapeJsResult(result)
        _lastDom.value = unescaped
        return unescaped
    }

    suspend fun clickElement(selectorOrIndex: String, webView: WebView? = activeWebView): String =
        unescapeJsResult(eval(webView, buildClickJs(selectorOrIndex)))

    suspend fun typeText(selectorOrIndex: String, text: String, webView: WebView? = activeWebView): String =
        unescapeJsResult(eval(webView, buildTypeJs(selectorOrIndex, text)))

    private suspend fun eval(webView: WebView?, script: String): String {
        if (webView == null) return """{"ok":false,"error":"Browser is not open"}"""
        return suspendCancellableCoroutine { cont ->
            webView.post {
                webView.evaluateJavascript(script) { value ->
                    if (cont.isActive) cont.resume(value ?: "null")
                }
            }
        }
    }

    internal fun unescapeJsResult(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.length >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
            return runCatching {
                JSONObject("{\"v\":$trimmed}").getString("v")
            }.getOrDefault(trimmed)
        }
        return trimmed
    }
}
