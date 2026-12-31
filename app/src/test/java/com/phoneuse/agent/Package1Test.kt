package com.phoneuse.agent

import com.phoneuse.app.OfflineModelManager
import com.phoneuse.app.VoiceGender
import com.phoneuse.voice.ElevenLabsVoices
import com.phoneuse.voice.VoiceLock
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import kotlin.math.PI
import kotlin.math.sin

class Package1Test {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun agentPromptUsesKairoWarmPersonaWithMultilingualSupport() {
        val instructions = AgentPrompt.INSTRUCTIONS
        assertTrue(instructions.contains("You are KAIRO"))
        assertTrue(instructions.contains("Bengali"))
        assertTrue(instructions.contains("Hindi"))
        assertTrue(instructions.contains("English"))
        assertTrue(instructions.contains("KAIRO chat"))
    }

    @Test
    fun skyVoicePresetExposesAoedeAndZephyr() {
        assertEquals("Aoede", VoiceGender.SKY.primaryGeminiVoice)
        assertTrue(VoiceGender.SKY.geminiVoices.contains("Aoede"))
        assertTrue(VoiceGender.SKY.geminiVoices.contains("Zephyr"))
    }

    @Test
    fun elevenLabsPresetsAndEndpointUrlAreValid() {
        assertTrue(ElevenLabsVoices.PRESETS.isNotEmpty())
        val first = ElevenLabsVoices.PRESETS.first()
        assertEquals(
            "https://api.elevenlabs.io/v1/text-to-speech/${first.id}",
            ElevenLabsVoices.endpointUrl(first.id),
        )
        assertEquals(first.name, ElevenLabsVoices.labelFor(first.id))
    }

    @Test
    fun offlineModelManagerImportsListsAndDeletesCustomGguf() = runBlocking {
        val dir = tempFolder.newFolder("models")
        val manager = OfflineModelManager(dir, OkHttpClient())
        val validBytes = byteArrayOf('G'.code.toByte(), 'G'.code.toByte(), 'U'.code.toByte(), 'F'.code.toByte(), 3, 0, 0, 0)

        val imported = manager.importCustomGguf("my custom/model.gguf", ByteArrayInputStream(validBytes))
        assertTrue(imported.isSuccess)
        val spec = imported.getOrThrow()
        assertTrue(spec.fileName.endsWith(".gguf"))
        assertTrue(manager.customModels.value.any { it.fileName == spec.fileName })

        val bad = manager.importCustomGguf("not_a_model.gguf", ByteArrayInputStream("NOT!".toByteArray()))
        assertTrue(bad.isFailure)

        assertTrue(manager.deleteCustom(spec.fileName))
        assertTrue(manager.customModels.value.isEmpty())
    }

    @Test
    fun voiceLockEnrollsAndGatesWithCosineSimilarity() {
        fun synthTone(freqHz: Double, phaseShift: Double = 0.0): ShortArray {
            val len = VoiceLock.SAMPLE_RATE / 2 // 0.5s
            return ShortArray(len) { i ->
                val t = i.toDouble() / VoiceLock.SAMPLE_RATE
                val v = 0.5 * sin(2.0 * PI * freqHz * t + phaseShift) +
                    0.2 * sin(2.0 * PI * (freqHz * 2.0) * t)
                (v * 20000.0).toInt().toShort()
            }
        }

        // Pure silence is rejected.
        assertNull(VoiceLock.extractEmbedding(ShortArray(4096)))

        val ownerA = VoiceLock.extractEmbedding(synthTone(220.0, 0.0))
        val ownerB = VoiceLock.extractEmbedding(synthTone(220.0, 0.3))
        val other = VoiceLock.extractEmbedding(synthTone(1450.0, 0.0))
        assertNotNull(ownerA)
        assertNotNull(ownerB)
        assertNotNull(other)

        val enrolled = VoiceLock.enroll(listOf(ownerA!!, ownerB!!))
        assertNotNull(enrolled)

        val serialized = VoiceLock.serializeEmbedding(enrolled!!)
        val restored = VoiceLock.deserializeEmbedding(serialized)
        assertNotNull(restored)
        assertEquals(VoiceLock.EMBEDDING_DIM, restored!!.size)

        val ownerScore = VoiceLock.cosineSimilarity(ownerA, restored)
        val otherScore = VoiceLock.cosineSimilarity(other!!, restored)
        assertTrue("Expected owner similarity ($ownerScore) > other ($otherScore)", ownerScore > otherScore)
        assertTrue(VoiceLock.isMatch(ownerA, restored, threshold = 0.90f))
        assertFalse(VoiceLock.isMatch(other, restored, threshold = 0.95f))
    }
}
