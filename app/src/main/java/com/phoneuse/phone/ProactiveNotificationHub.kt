package com.phoneuse.phone

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Important incoming notification awaiting explicit user confirmation before KAIRO acts. */
data class ProactiveAlert(
    val key: String,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val text: String,
    val postedAt: Long,
    val suggestedAction: String,
)

/**
 * Classifies incoming notifications for importance and holds the latest alert requiring
 * explicit user confirmation before KAIRO takes any action.
 */
object ProactiveNotificationHub {
    private val _pending = MutableStateFlow<ProactiveAlert?>(null)
    val pending: StateFlow<ProactiveAlert?> = _pending.asStateFlow()

    @Volatile
    var enabled: Boolean = false

    private val IMPORTANT_PACKAGES = setOf(
        "com.whatsapp",
        "com.whatsapp.w4b",
        "org.telegram.messenger",
        "com.google.android.apps.messaging",
        "com.samsung.android.messaging",
        "com.google.android.gm",
        "com.google.android.calendar",
    )

    private val URGENT_KEYWORDS = listOf(
        "urgent", "asap", "emergency", "missed call", "payment", "due", "delivery", "meeting", "reminder",
        "জরুরি", "জরুরী", "মিসড কল", "पेमेंट", "जरूरी", "मीटिंग", "अर्जेंट",
    )

    fun evaluate(n: StoredNotification): ProactiveAlert? {
        if (!enabled) return null
        val combined = "${n.title} ${n.text}".lowercase()
        val isImportantApp = n.packageName in IMPORTANT_PACKAGES
        val isUrgent = URGENT_KEYWORDS.any { combined.contains(it) }
        if (!isImportantApp && !isUrgent) return null

        val suggestion = when {
            combined.contains("missed call") || combined.contains("মিসড কল") -> "Ask to call back?"
            n.packageName in IMPORTANT_PACKAGES -> "Draft a reply or summarize?"
            else -> "Review and suggest an action?"
        }
        return ProactiveAlert(
            key = n.key,
            packageName = n.packageName,
            appLabel = n.appLabel,
            title = n.title,
            text = n.text,
            postedAt = n.postedAt,
            suggestedAction = suggestion,
        )
    }

    fun post(n: StoredNotification) {
        evaluate(n)?.let { _pending.value = it }
    }

    fun dismiss() {
        _pending.value = null
    }
}
