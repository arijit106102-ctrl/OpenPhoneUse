package com.phoneuse.assist

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.app.NotificationCompat
import com.phoneuse.R
import com.phoneuse.app.AppGraph
import com.phoneuse.app.ControlSpeed
import com.phoneuse.i18n.tr
import com.phoneuse.ui.MainActivity
import com.phoneuse.voice.VoiceLock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Background wake-word listener for "Hey Kairo".
 * Respects [VoiceLock] when enrolled and auto-stops in [ControlSpeed.SLOW] (Low-end) mode.
 */
class HeyKairoWakeService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private var recognizer: SpeechRecognizer? = null
    @Volatile
    private var active = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
        active = true
        mainHandler.post { startListening() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        serviceScope.launch {
            val speed = AppGraph.settings.controlSpeed.first()
            if (speed == ControlSpeed.SLOW) {
                Log.i(TAG, "Auto-stopping Hey Kairo wake-word service in Slow (Low-end) mode")
                stopSelf()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        active = false
        mainHandler.post {
            runCatching { recognizer?.destroy() }
            recognizer = null
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startForegroundNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm != null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    tr("Hey Kairo Wake-Up", "Hey Kairo 음성 호출"),
                    NotificationManager.IMPORTANCE_LOW,
                ),
            )
        }
        val pi = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_phoneuse)
            .setContentTitle(tr("Hey Kairo is listening", "Hey Kairo 대기 중"))
            .setContentText(tr("Say \"Hey Kairo\" to open the assistant overlay", "\"Hey Kairo\"라고 말해 어시스턴트를 여세요"))
            .setOngoing(true)
            .setContentIntent(pi)
            .build()
        startForeground(NOTIFICATION_ID, n)
    }

    private fun startListening() {
        if (!active) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) return
        runCatching {
            recognizer?.destroy()
            val sr = SpeechRecognizer.createSpeechRecognizer(this)
            recognizer = sr
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = Unit
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit
                override fun onError(error: Int) = scheduleRestart(650L)
                override fun onPartialResults(partialResults: Bundle?) {
                    checkMatches(partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION))
                }
                override fun onResults(results: Bundle?) {
                    val triggered = checkMatches(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION))
                    if (!triggered) scheduleRestart(400L)
                }
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }
            sr.startListening(intent)
        }.onFailure {
            scheduleRestart(1500L)
        }
    }

    private fun checkMatches(results: List<String>?): Boolean {
        val hit = results?.any { containsWakePhrase(it) } == true
        if (!hit) return false
        serviceScope.launch {
            val speed = AppGraph.settings.controlSpeed.first()
            if (speed == ControlSpeed.SLOW) {
                stopSelf()
                return@launch
            }
            val lockEnabled = AppGraph.settings.voiceLockEnabled.first()
            val profileRaw = AppGraph.settings.voiceLockProfile.first()
            val enrolled = VoiceLock.deserializeEmbedding(profileRaw)
            if (lockEnabled && enrolled != null) {
                val threshold = AppGraph.settings.voiceLockThreshold.first()
                val pcm = VoiceLock.recordSample(1500L)
                val emb = pcm?.let { VoiceLock.extractEmbedding(it) }
                if (emb == null || VoiceLock.cosineSimilarity(emb, enrolled) < threshold) {
                    Log.i(TAG, "Wake-word ignored: Voice Lock did not match owner voice")
                    scheduleRestart(500L)
                    return@launch
                }
            }
            launchGlowOverlay(applicationContext)
            scheduleRestart(1800L)
        }
        return true
    }

    private fun scheduleRestart(delayMs: Long) {
        if (!active) return
        mainHandler.postDelayed({ startListening() }, delayMs)
    }

    companion object {
        private const val TAG = "HeyKairoWake"
        private const val CHANNEL_ID = "hey_kairo_wake"
        private const val NOTIFICATION_ID = 4401

        private val WAKE_PATTERNS = listOf(
            "hey kairo",
            "hey cairo",
            "hey kiro",
            "hey kyro",
            "ok kairo",
            "hi kairo",
            "হে কাইরো",
            "हे कायरो",
        )

        fun containsWakePhrase(transcript: String): Boolean {
            val norm = transcript.trim().lowercase().replace(Regex("\\s+"), " ")
            return WAKE_PATTERNS.any { norm.contains(it) }
        }

        fun launchGlowOverlay(context: Context) {
            val intent = Intent(context, AssistVoiceActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(AssistVoiceActivity.EXTRA_GLOW_OVERLAY, true)
            }
            runCatching { context.startActivity(intent) }
        }

        fun start(context: Context) {
            val intent = Intent(context, HeyKairoWakeService::class.java)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, HeyKairoWakeService::class.java)) }
        }
    }
}
