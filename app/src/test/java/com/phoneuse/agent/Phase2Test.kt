package com.phoneuse.agent

import androidx.compose.ui.graphics.Color
import com.phoneuse.app.AccentPreset
import com.phoneuse.connectors.Connectors
import com.phoneuse.risk.RiskCategory
import com.phoneuse.screen.CompressedScreen
import com.phoneuse.ui.theme.DarkPu
import com.phoneuse.ui.theme.glowGradient
import com.phoneuse.ui.theme.withAccent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class Phase2Test {

    @get:Rule
    val tmp = TemporaryFolder()

    private val ctx = object : ToolContext {
        override val screen: CompressedScreen? = null
        override suspend fun settled(head: String, afterTool: String?, launched: String?) =
            ToolResult(head, null, null, null)
    }

    @Test
    fun darkThemeUsesPureAmoledPitchBlackAndDistinctAccentPresets() {
        assertEquals(Color(0xFF000000), DarkPu.bg)
        assertEquals(Color(0xFF000000), DarkPu.surface)
        assertEquals(Color(0xFF000000), DarkPu.skyTop)
        assertEquals(Color(0xFF000000), DarkPu.skyMid)

        val primaries = AccentPreset.entries.map { DarkPu.withAccent(it).primary }.toSet()
        assertEquals(4, primaries.size)
        for (preset in AccentPreset.entries) {
            assertTrue(preset.glowGradient().size >= 3)
        }
    }

    @Test
    fun localCodingModuleEnforcesSandboxAndStrictApproval() = runTest {
        val gate = FakeUserGate().apply { confirmResult = false }
        val module = LocalCodingModule(tmp.root, gate)

        // Write denied when user declines confirmation.
        val writeArgs = buildJsonObject {
            put("path", "src/hello.kt")
            put("content", "fun main() = println(\"hi\")\n")
        }
        val denied = module.run(LocalCodingModule.TOOL_WRITE, writeArgs, ctx)
        assertEquals("CANCELLED by user", denied.output)
        assertEquals(listOf(RiskCategory.CHANGE), gate.confirms.map { it.first })
        assertFalse(tmp.root.resolve("src/hello.kt").exists())

        // Write succeeds once approved.
        gate.confirms.clear()
        gate.confirmResult = true
        val written = module.run(LocalCodingModule.TOOL_WRITE, writeArgs, ctx)
        assertTrue(written.output.startsWith("Wrote src/hello.kt"))

        // Read, list, and search work directly inside sandbox.
        val listed = module.run(LocalCodingModule.TOOL_LIST, buildJsonObject {}, ctx)
        assertTrue(listed.output.contains("src/hello.kt"))
        val read = module.run(LocalCodingModule.TOOL_READ, buildJsonObject { put("path", "src/hello.kt") }, ctx)
        assertTrue(read.output.contains("println"))
        val search = module.run(LocalCodingModule.TOOL_SEARCH, buildJsonObject { put("query", "println") }, ctx)
        assertTrue(search.output.contains("src/hello.kt:1:"))

        // Patch requires CHANGE approval.
        gate.confirms.clear()
        val patch = module.run(
            LocalCodingModule.TOOL_PATCH,
            buildJsonObject {
                put("path", "src/hello.kt")
                put("target", "\"hi\"")
                put("replacement", "\"aura\"")
            },
            ctx,
        )
        assertTrue(patch.output.startsWith("Patched"))
        assertEquals(listOf(RiskCategory.CHANGE), gate.confirms.map { it.first })
        assertTrue(tmp.root.resolve("src/hello.kt").readText().contains("\"aura\""))

        // Path traversal is blocked.
        val escaped = module.run(LocalCodingModule.TOOL_READ, buildJsonObject { put("path", "../escape.txt") }, ctx)
        assertTrue(escaped.output.startsWith("ERROR: sandbox violation"))

        // Delete requires DELETE approval and cancels when denied.
        gate.confirms.clear()
        gate.confirmResult = false
        val delDenied = module.run(LocalCodingModule.TOOL_DELETE, buildJsonObject { put("path", "src/hello.kt") }, ctx)
        assertEquals("CANCELLED by user", delDenied.output)
        assertEquals(listOf(RiskCategory.DELETE), gate.confirms.map { it.first })
        assertTrue(tmp.root.resolve("src/hello.kt").exists())
    }

    @Test
    fun localhostMcpUrlsAndStrictRiskFloor() {
        assertTrue(Connectors.isAllowedUrl("https://mcp.notion.com/mcp"))
        assertTrue(Connectors.isAllowedUrl("http://127.0.0.1:8080/mcp"))
        assertTrue(Connectors.isAllowedUrl("http://localhost:3000/mcp"))
        assertTrue(Connectors.isLocalhostUrl("http://127.0.0.1:8080/mcp"))
        assertTrue(Connectors.isLocalhostUrl("http://localhost:3000/mcp"))

        assertFalse(Connectors.isAllowedUrl("http://example.com/mcp"))
        assertFalse(Connectors.isAllowedUrl("http://user:pass@127.0.0.1:8080/mcp"))
        assertFalse(Connectors.isLocalhostUrl("https://mcp.notion.com/mcp"))

        assertEquals(RiskCategory.DELETE, Connectors.strictMcpRiskFloor("run_shell"))
        assertEquals(RiskCategory.DELETE, Connectors.strictMcpRiskFloor("exec_command"))
        assertEquals(RiskCategory.DELETE, Connectors.strictMcpRiskFloor("delete_file"))
        assertEquals(RiskCategory.CHANGE, Connectors.strictMcpRiskFloor("write_file"))
        assertEquals(RiskCategory.CHANGE, Connectors.strictMcpRiskFloor("patch_note"))
        assertNull(Connectors.strictMcpRiskFloor("read_file"))
        assertNull(Connectors.strictMcpRiskFloor("search_notes"))
    }
}
