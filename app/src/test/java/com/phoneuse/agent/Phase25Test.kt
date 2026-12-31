package com.phoneuse.agent

import com.phoneuse.app.CompatibleEndpoints
import com.phoneuse.app.OfflineDownloadState
import com.phoneuse.app.OfflineModelManager
import com.phoneuse.app.OfflineModelSpec
import com.phoneuse.app.SkillStore
import com.phoneuse.app.VoiceGender
import com.phoneuse.chat.ChatDbSchema
import com.phoneuse.live.LiveProtocol
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class Phase25Test {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun providerPresetsIncludeOpenRouterGroqAndLocalhost() {
        val names = CompatibleEndpoints.PRESETS.map { it.name }.toSet()
        assertTrue(names.contains("OpenRouter"))
        assertTrue(names.contains("Groq"))
        assertTrue(names.contains("llama.cpp"))
        assertEquals(CompatibleEndpoints.Parsed.Ok("http://127.0.0.1:8080/v1/"), CompatibleEndpoints.parse("http://127.0.0.1:8080/v1"))
        assertEquals(CompatibleEndpoints.Parsed.Ok("https://openrouter.ai/api/v1/"), CompatibleEndpoints.parse("https://openrouter.ai/api/v1/chat/completions"))
    }

    @Test
    fun offlineModelManagerDownloadsTracksAndDeletes() = runTest {
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody("fake-gguf-binary-payload"))
        server.start()
        try {
            val manager = OfflineModelManager(tmp.newFolder("models"), OkHttpClient())
            val spec = OfflineModelSpec(
                id = "test-gguf",
                name = "Test Model",
                fileName = "test.gguf",
                approxSizeLabel = "24 B",
                approxBytes = 24L,
                downloadUrl = server.url("/test.gguf").toString(),
                description = "unit test",
            )
            manager.download(spec)
            val state = manager.states.value[spec.id]
            assertTrue(state is OfflineDownloadState.Ready)
            assertTrue(manager.fileFor(spec).exists())

            assertTrue(manager.delete(spec))
            assertFalse(manager.fileFor(spec).exists())
            assertTrue(OfflineModelManager.CATALOG.any { it.name.contains("Qwen 2.5 1.5B") })
            assertTrue(OfflineModelManager.CATALOG.any { it.name.contains("Qwen 2.5 3B") })
            assertEquals("1.50 GB", OfflineModelManager.formatBytes(1_500_000_000L))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun chatDbSchemaIncludesPinnedColumnMigrationV13() {
        assertEquals(13, ChatDbSchema.VERSION)
        val migration = ChatDbSchema.migrations(12, 13)
        assertTrue(migration.any { it.contains("ADD COLUMN pinned") })
        assertTrue(ChatDbSchema.create.any { it.contains("ADD COLUMN pinned") })
    }

    @Test
    fun skillStoreSupportsCrudPersistenceAndPromptBlock() {
        val file = tmp.root.resolve("skills.json")
        val store = SkillStore(file)
        val s1 = store.add("Morning Brief", "Daily summary", "Summarize calendar and top alerts.")
        assertEquals(1, store.skills.value.size)
        assertTrue(store.activePromptBlock().contains("Morning Brief"))

        store.update(s1.id, "Morning Brief v2", "Updated", "List calendar then weather.")
        assertEquals("Morning Brief v2", store.skills.value.single().name)

        store.toggle(s1.id, false)
        assertEquals("", store.activePromptBlock())

        val reloaded = SkillStore(file)
        assertEquals(1, reloaded.skills.value.size)
        assertFalse(reloaded.skills.value.single().enabled)

        reloaded.delete(s1.id)
        assertTrue(reloaded.skills.value.isEmpty())
    }

    @Test
    fun voiceGenderMapsToGeminiVoicesAndTtsPitch() {
        assertEquals("Aoede", VoiceGender.FEMALE.primaryGeminiVoice)
        assertTrue(VoiceGender.FEMALE.geminiVoices.contains("Kore"))
        assertEquals("Puck", VoiceGender.MALE.primaryGeminiVoice)
        assertTrue(VoiceGender.MALE.geminiVoices.contains("Fenrir"))
        assertTrue(VoiceGender.FEMALE.ttsPitch > VoiceGender.MALE.ttsPitch)

        val femaleSetup = LiveProtocol.setup(control = true, voiceName = VoiceGender.FEMALE.primaryGeminiVoice)
        val maleSetup = LiveProtocol.setup(control = true, voiceName = VoiceGender.MALE.primaryGeminiVoice)
        assertTrue(femaleSetup.contains("\"voiceName\":\"Aoede\""))
        assertTrue(maleSetup.contains("\"voiceName\":\"Puck\""))
    }
}
