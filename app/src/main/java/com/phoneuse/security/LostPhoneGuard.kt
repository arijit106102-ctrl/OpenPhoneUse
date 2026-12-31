package com.phoneuse.security

import android.Manifest
import android.annotation.SuppressLint
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telephony.SmsManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.phoneuse.app.AppGraph
import kotlinx.coroutines.flow.first
import java.security.MessageDigest
import java.util.Locale

/** Configuration snapshot for Lost-Phone Guard. */
data class LostPhoneConfig(
    val enabled: Boolean = false,
    val secretCode: String = "",
    val ownerContact: String = "",
)

/**
 * Lost-Phone Guard: triggered by a configurable secret SMS code to lock the device screen
 * (via [KairoDeviceAdminReceiver]), ring a loud alarm, and reply with GPS location,
 * battery status, and owner contact info.
 */
object LostPhoneGuard {
    private const val TAG = "LostPhoneGuard"
    private const val ALARM_AUTO_STOP_MS = 60_000L

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    @Volatile
    private var activeRingtone: Ringtone? = null
    private var autoStopRunnable: Runnable? = null

    fun adminComponent(context: Context): ComponentName =
        ComponentName(context, KairoDeviceAdminReceiver::class.java)

    fun isAdminActive(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager ?: return false
        return dpm.isAdminActive(adminComponent(context))
    }

    fun activateAdminIntent(context: Context): Intent =
        Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent(context))
            putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "Allows KAIRO Lost-Phone Guard to lock the screen when your secret SMS code is received.",
            )
        }

    /**
     * Returns true if [messageBody] equals (trimmed, case-sensitive) or starts with the configured
     * [secretCode] followed by whitespace, using constant-time byte comparison to avoid timing leaks.
     */
    fun isTriggered(messageBody: String, secretCode: String): Boolean {
        val code = secretCode.trim()
        if (code.length < 4) return false
        val body = messageBody.trim()
        val candidate = body.split(Regex("\\s+"), limit = 2).firstOrNull() ?: return false
        return MessageDigest.isEqual(candidate.toByteArray(Charsets.UTF_8), code.toByteArray(Charsets.UTF_8))
    }

    fun lockScreen(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager ?: return false
        if (!dpm.isAdminActive(adminComponent(context))) return false
        return runCatching {
            dpm.lockNow()
            true
        }.onFailure {
            Log.w(TAG, "lockNow failed: ${it.javaClass.simpleName}")
        }.getOrDefault(false)
    }

    fun ringAlarm(context: Context, autoStopMs: Long = ALARM_AUTO_STOP_MS): Boolean {
        val app = context.applicationContext
        return runCatching {
            val am = app.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            am?.let {
                val max = it.getStreamMaxVolume(AudioManager.STREAM_ALARM)
                it.setStreamVolume(AudioManager.STREAM_ALARM, max, 0)
            }
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: return false
            val ringtone = RingtoneManager.getRingtone(app, uri) ?: return false
            ringtone.audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ringtone.isLooping = true
            }
            mainHandler.post {
                stopAlarm()
                activeRingtone = ringtone
                ringtone.play()
                val stopper = Runnable { stopAlarm() }
                autoStopRunnable = stopper
                mainHandler.postDelayed(stopper, autoStopMs)
            }
            true
        }.onFailure {
            Log.w(TAG, "ringAlarm failed: ${it.javaClass.simpleName}")
        }.getOrDefault(false)
    }

    fun stopAlarm() {
        autoStopRunnable?.let { mainHandler.removeCallbacks(it) }
        autoStopRunnable = null
        runCatching { activeRingtone?.stop() }
        activeRingtone = null
    }

    fun batteryStatus(context: Context): String {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        return when {
            pct < 0 -> "Battery: unknown"
            charging -> "Battery: $pct% (charging)"
            else -> "Battery: $pct%"
        }
    }

    @SuppressLint("MissingPermission")
    fun bestLastLocation(context: Context): Location? {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) return null
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = buildList {
            if (fine) add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
        }
        return providers.mapNotNull { provider ->
            runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
        }.maxByOrNull { it.time }
    }

    fun buildReplyText(context: Context, ownerContact: String): String {
        val loc = bestLastLocation(context)
        val locationLine = if (loc != null) {
            val lat = String.format(Locale.US, "%.6f", loc.latitude)
            val lon = String.format(Locale.US, "%.6f", loc.longitude)
            "Location: https://maps.google.com/?q=$lat,$lon (±${loc.accuracy.toInt()}m)"
        } else {
            "Location: unavailable (grant location permission)"
        }
        val batteryLine = batteryStatus(context)
        val contact = ownerContact.trim()
        return buildString {
            append("KAIRO Lost-Phone Guard\n")
            append(locationLine)
            append("\n")
            append(batteryLine)
            if (contact.isNotEmpty()) {
                append("\nOwner contact: ")
                append(contact)
            }
        }
    }

    fun sendSmsReply(context: Context, sender: String, message: String): Boolean {
        if (sender.isBlank()) return false
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            return false
        }
        return runCatching {
            val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            } ?: return false
            val parts = smsManager.divideMessage(message)
            if (parts.size > 1) {
                smsManager.sendMultipartTextMessage(sender, null, parts, null, null)
            } else {
                smsManager.sendTextMessage(sender, null, message, null, null)
            }
            true
        }.onFailure {
            Log.w(TAG, "SMS reply failed: ${it.javaClass.simpleName}")
        }.getOrDefault(false)
    }

    suspend fun handleIncomingSms(context: Context, sender: String, body: String): Boolean {
        val settings = AppGraph.settings
        val enabled = settings.lostPhoneEnabled.first()
        if (!enabled) return false
        val code = settings.lostPhoneSecretCode.first()
        if (!isTriggered(body, code)) return false
        val owner = settings.lostPhoneOwnerContact.first()
        lockScreen(context)
        ringAlarm(context)
        val reply = buildReplyText(context, owner)
        sendSmsReply(context, sender, reply)
        return true
    }
}
