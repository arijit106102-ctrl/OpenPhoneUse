package com.phoneuse.voice

import android.content.Context
import android.media.MediaPlayer
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File

/** Preset ElevenLabs voices selectable in Settings -> Voice. */
data class ElevenLabsVoice(
    val id: String,
    val name: String,
    val description: String,
)

object ElevenLabsVoices {
    const val DEFAULT_VOICE_ID = "21m00Tcm4TlvDq8ikWAM"

    val PRESETS: List<ElevenLabsVoice> = listOf(
        ElevenLabsVoice("21m00Tcm4TlvDq8ikWAM", "Rachel", "Calm, warm, expressive"),
        ElevenLabsVoice("9BWtsMINqrJLrRacOk9x", "Aria", "Natural, friendly, conversational"),
        ElevenLabsVoice("EXAVITQu4vr4xnSDxMaL", "Sarah", "Soft, clear, reassuring"),
        ElevenLabsVoice("CwhRBWXzGAHq8TQ4Fs17", "Roger", "Confident, smooth, laid-back"),
        ElevenLabsVoice("pNInz6obpgDQGcFmaJgB", "Adam", "Deep, crisp, steady"),
    )

    fun endpointUrl(voiceId: String): String {
        val safeId = voiceId.trim().ifEmpty { DEFAULT_VOICE_ID }
        return "https://api.elevenlabs.io/v1/text-to-speech/$safeId"
    }

    fun labelFor(voiceId: String): String =
        PRESETS.firstOrNull { it.id == voiceId }?.name ?: "Custom (${voiceId.take(6)})"
}

/**
 * Lightweight ElevenLabs REST TTS helper. Synthesizes MP3 audio to app cache and plays it
 * via [MediaPlayer]; returns false on missing key or network error so callers can fall back to Android TTS.
 */
object ElevenLabsTts {
    private const val TAG = "ElevenLabsTts"
    private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()

    @Volatile
    private var activePlayer: MediaPlayer? = null

    fun stop() {
        runCatching {
            activePlayer?.let { p ->
                if (p.isPlaying) p.stop()
                p.release()
            }
        }
        activePlayer = null
    }

    suspend fun speak(
        context: Context,
        http: OkHttpClient,
        apiKey: String,
        voiceId: String,
        text: String,
        onDone: () -> Unit = {},
    ): Boolean = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        val trimmed = text.trim()
        if (key.isEmpty() || trimmed.isEmpty()) return@withContext false

        val payload = buildJsonObject {
            put("text", trimmed.take(2500))
            put("model_id", "eleven_multilingual_v2")
        }.toString()

        val request = Request.Builder()
            .url(ElevenLabsVoices.endpointUrl(voiceId))
            .header("xi-api-key", key)
            .header("Accept", "audio/mpeg")
            .post(payload.toRequestBody(JSON_TYPE))
            .build()

        val audioFile = File(context.cacheDir, "kairo_elevenlabs_tts.mp3")
        try {
            http.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.w(TAG, "ElevenLabs HTTP ${resp.code}")
                    return@withContext false
                }
                audioFile.outputStream().use { out ->
                    resp.body.byteStream().copyTo(out)
                }
            }
            if (!audioFile.exists() || audioFile.length() == 0L) return@withContext false
            withContext(Dispatchers.Main) {
                stop()
                val player = MediaPlayer().apply {
                    setDataSource(audioFile.absolutePath)
                    setOnCompletionListener {
                        stop()
                        onDone()
                    }
                    setOnErrorListener { _, _, _ ->
                        stop()
                        onDone()
                        true
                    }
                    prepare()
                    start()
                }
                activePlayer = player
            }
            true
        } catch (e: Exception) {
            Log.w(TAG, "ElevenLabs TTS failed", e)
            false
        }
    }
}
