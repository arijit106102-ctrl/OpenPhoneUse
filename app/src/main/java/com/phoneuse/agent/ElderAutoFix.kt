package com.phoneuse.agent

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.provider.Settings
import com.phoneuse.app.FontSize

enum class ElderFixAction {
    NAV_MODE_SETTINGS,
    VOLUME_UP,
    VOLUME_MAX,
    VOLUME_DOWN,
    BRIGHTNESS_SETTINGS,
    FONT_BIGGER,
    FONT_SMALLER,
    WIFI_SETTINGS,
}

data class ElderFixMatch(
    val action: ElderFixAction,
    val reply: String,
)

/**
 * Elder-Friendly Auto-Fix Mode: recognizes simple English, Bengali (বাংলা), and Hindi (हिन्दी)
 * troubleshooting requests (3-button nav vs gestures, volume, brightness, font size, Wi-Fi)
 * and resolves them directly with one step and zero confusion.
 */
object ElderAutoFix {
    fun match(raw: String): ElderFixMatch? {
        val q = raw.trim().lowercase()
        if (q.isEmpty()) return null

        // 3-button navigation vs gesture navigation
        if (containsAny(q, "3-button", "3 button", "back button", "home button", "navigation bar", "gesture nav", "নেভিগেশন", "ব্যাক বোতাম", "বোতাম", "बटन", "नेविगेशन", "जेस्चर")) {
            return ElderFixMatch(
                ElderFixAction.NAV_MODE_SETTINGS,
                "Opening Navigation settings so you can pick 3-button or gesture navigation.",
            )
        }
        // Volume max / up / down
        if (containsAny(q, "volume max", "full volume", "loudest", "শব্দ পুরো", "আওয়াজ পুরো", "আওয়াজ পুরো", "आवाज़ फुल", "आवाज फुल")) {
            return ElderFixMatch(ElderFixAction.VOLUME_MAX, "Turned media & ring volume up to maximum.")
        }
        if (containsAny(q, "volume up", "louder", "increase volume", "no sound", "can't hear", "সাউন্ড বাড়াও", "সাউন্ড বাড়াও", "আওয়াজ বাড়াও", "আওয়াজ বাড়াও", "শব্দ বাড়াও", "आवाज़ बढ़ाओ", "आवाज बढ़ाओ", "वॉल्यूम बढ़ाओ")) {
            return ElderFixMatch(ElderFixAction.VOLUME_UP, "Turned the volume up for you.")
        }
        if (containsAny(q, "volume down", "quieter", "lower volume", "decrease volume", "সাউন্ড কমাও", "আওয়াজ কমাও", "আওয়াজ কমাও", "শব্দ কমাও", "आवाज़ कम", "आवाज कम", "वॉल्यूम कम")) {
            return ElderFixMatch(ElderFixAction.VOLUME_DOWN, "Turned the volume down a notch.")
        }
        // Brightness / screen too dim
        if (containsAny(q, "brightness", "too dark", "too dim", "screen bright", "আলো বাড়াও", "আলো বাড়াও", "ব্রাইটনেস", "রোশনি", "ব্রাইট", "ब्राइटनेस", "रोशनी", "स्क्रीन अंधेरा")) {
            return ElderFixMatch(ElderFixAction.BRIGHTNESS_SETTINGS, "Opening Display settings so you can brighten the screen comfortably.")
        }
        // Font size / text bigger or smaller
        if (containsAny(q, "bigger text", "larger text", "big font", "text bigger", "font bigger", "can't read", "লেখা বড়", "লেখা বড়", "বড় ফন্ট", "বড় ফন্ট", "बड़ा टेक्स्ट", "बड़े अक्षर", "फ़ॉन्ट बड़ा", "फॉन्ट बड़ा")) {
            return ElderFixMatch(ElderFixAction.FONT_BIGGER, "Switched KAIRO text size to Largest for easier reading.")
        }
        if (containsAny(q, "smaller text", "small font", "normal text", "reset font", "লেখা ছোট", "ছোট ফন্ট", "छोटा टेक्स्ट", "छोटे अक्षर", "फॉन्ट छोटा")) {
            return ElderFixMatch(ElderFixAction.FONT_SMALLER, "Reset KAIRO text size back to Default.")
        }
        // Wi-Fi
        if (containsAny(q, "wifi", "wi-fi", "internet not working", "no internet", "ওয়াইফাই", "ওয়াইফাই", "ইন্টারনেট", "वाईफाई", "वाई-फाई", "इंटरनेट")) {
            return ElderFixMatch(ElderFixAction.WIFI_SETTINGS, "Opening Wi-Fi settings so you can check or reconnect right away.")
        }
        return null
    }

    fun execute(
        context: Context,
        action: ElderFixAction,
        onFontSize: (FontSize) -> Unit = {},
    ): Boolean = runCatching {
        when (action) {
            ElderFixAction.NAV_MODE_SETTINGS -> {
                val intent = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                true
            }
            ElderFixAction.VOLUME_UP -> {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                am.adjustStreamVolume(AudioManager.STREAM_RING, AudioManager.ADJUST_RAISE, 0)
                true
            }
            ElderFixAction.VOLUME_MAX -> {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                am.setStreamVolume(AudioManager.STREAM_MUSIC, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC), AudioManager.FLAG_SHOW_UI)
                am.setStreamVolume(AudioManager.STREAM_RING, am.getStreamMaxVolume(AudioManager.STREAM_RING), 0)
                true
            }
            ElderFixAction.VOLUME_DOWN -> {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                true
            }
            ElderFixAction.BRIGHTNESS_SETTINGS -> {
                context.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            }
            ElderFixAction.FONT_BIGGER -> {
                onFontSize(FontSize.LARGEST)
                true
            }
            ElderFixAction.FONT_SMALLER -> {
                onFontSize(FontSize.DEFAULT)
                true
            }
            ElderFixAction.WIFI_SETTINGS -> {
                context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            }
        }
    }.getOrDefault(false)

    private fun containsAny(haystack: String, vararg needles: String): Boolean =
        needles.any { haystack.contains(it) }
}
