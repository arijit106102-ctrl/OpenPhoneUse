package com.phoneuse.routine

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.phoneuse.notify.NotifyActionReceiver
import java.util.concurrent.TimeUnit

/** Parsed smart reminder extracted from a voice or chat command. */
data class ParsedSmartReminder(
    val triggerAtMillis: Long,
    val delayMillis: Long,
    val message: String,
)

/**
 * Lightweight multilingual Smart Reminder parser & scheduler (English / Bengali / Hindi).
 * Detects relative durations ("in 10 minutes", "in 2 hours", "10 মিনিট পরে", "10 मिनट बाद")
 * and schedules an exact/inexact alarm notification via [AlarmManager].
 */
object SmartReminder {
    private val EN_REGEX = Regex(
        """(?i)(?:remind\s+me|set\s+(?:a\s+)?reminder|alarm)\s+(?:in|after)\s+(\d+)\s*(s|sec|secs|second|seconds|m|min|mins|minute|minutes|h|hr|hrs|hour|hours)\b(?:\s+(?:to|for|about)\s+(.+))?""",
    )
    private val BN_REGEX = Regex(
        """(\d+)\s*(মিনিট|ঘণ্টা|ঘন্টা|সেকেন্ড)\s*(?:পর|পরে)\s*(?:মনে\s*করি(?:য়ে|য়ে)\s*দাও|অ্যালার্ম|রিমাইন্ডার)(?:\s+(.+))?""",
    )
    private val HI_REGEX = Regex(
        """(\d+)\s*(मिनट|घंटे|घंटा|सेकंड)\s*बाद\s*(?:याद\s*दिला(?:ना|ओ|दो)|अलार्म|रिमाइंडर)(?:\s+(.+))?""",
    )

    fun parse(text: String, nowMs: Long = System.currentTimeMillis()): ParsedSmartReminder? {
        val trimmed = text.trim()
        EN_REGEX.find(trimmed)?.let { m ->
            val amount = m.groupValues[1].toLongOrNull() ?: return null
            val unit = m.groupValues[2].lowercase()
            val delay = when {
                unit.startsWith("h") -> TimeUnit.HOURS.toMillis(amount)
                unit.startsWith("m") -> TimeUnit.MINUTES.toMillis(amount)
                else -> TimeUnit.SECONDS.toMillis(amount)
            }
            val msg = m.groupValues[3].trim().ifEmpty { "Reminder" }
            return ParsedSmartReminder(nowMs + delay, delay, msg)
        }
        BN_REGEX.find(trimmed)?.let { m ->
            val amount = m.groupValues[1].toLongOrNull() ?: return null
            val unit = m.groupValues[2]
            val delay = when {
                unit.startsWith("ঘ") -> TimeUnit.HOURS.toMillis(amount)
                unit.startsWith("ম") -> TimeUnit.MINUTES.toMillis(amount)
                else -> TimeUnit.SECONDS.toMillis(amount)
            }
            val msg = m.groupValues[3].trim().ifEmpty { "রিমাইন্ডার" }
            return ParsedSmartReminder(nowMs + delay, delay, msg)
        }
        HI_REGEX.find(trimmed)?.let { m ->
            val amount = m.groupValues[1].toLongOrNull() ?: return null
            val unit = m.groupValues[2]
            val delay = when {
                unit.startsWith("घ") -> TimeUnit.HOURS.toMillis(amount)
                unit.startsWith("म") -> TimeUnit.MINUTES.toMillis(amount)
                else -> TimeUnit.SECONDS.toMillis(amount)
            }
            val msg = m.groupValues[3].trim().ifEmpty { "रिमाइंडर" }
            return ParsedSmartReminder(nowMs + delay, delay, msg)
        }
        return null
    }

    fun schedule(context: Context, reminder: ParsedSmartReminder): Boolean {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        val requestCode = (reminder.triggerAtMillis xor reminder.message.hashCode().toLong()).toInt()
        val intent = Intent(context, NotifyActionReceiver::class.java).apply {
            action = "com.phoneuse.action.SMART_REMINDER"
            putExtra("message", reminder.message)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return runCatching {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.triggerAtMillis, pi)
            true
        }.getOrDefault(false)
    }
}
