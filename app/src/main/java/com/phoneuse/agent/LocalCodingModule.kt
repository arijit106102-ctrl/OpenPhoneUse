package com.phoneuse.agent

import com.phoneuse.model.ToolSpec
import com.phoneuse.risk.RiskCategory
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File

/**
 * Sandboxed local coding tools scoped strictly inside [root].
 * - Read/list/search run directly inside the sandbox.
 * - Write/patch require explicit [RiskCategory.CHANGE] approval via [gate].
 * - Delete requires explicit [RiskCategory.DELETE] approval via [gate].
 */
class LocalCodingModule(
    private val root: File,
    private val gate: UserGate,
) : ToolModule {

    private val canonicalRoot: File by lazy {
        if (!root.exists()) root.mkdirs()
        root.canonicalFile
    }

    override val specs: List<ToolSpec> = listOf(
        ToolSpec(
            name = TOOL_LIST,
            description = "List files inside the local coding workspace sandbox.",
            parameters = objSchema(
                "subpath" to strProp("Optional relative directory inside the workspace (default: root)."),
                "max_files" to intProp("Maximum number of entries to return (default: 100)."),
            ),
        ),
        ToolSpec(
            name = TOOL_READ,
            description = "Read a text file from the local coding workspace with optional 1-based line range.",
            parameters = objSchema(
                "path" to strProp("Relative file path inside the workspace."),
                "start_line" to intProp("Optional 1-based start line."),
                "end_line" to intProp("Optional 1-based end line (inclusive)."),
                required = listOf("path"),
            ),
        ),
        ToolSpec(
            name = TOOL_WRITE,
            description = "Create or overwrite a text file in the local coding workspace (requires user approval).",
            parameters = objSchema(
                "path" to strProp("Relative file path inside the workspace."),
                "content" to strProp("Full file contents to write."),
                required = listOf("path", "content"),
            ),
        ),
        ToolSpec(
            name = TOOL_PATCH,
            description = "Replace one exact target snippet in a workspace file (requires user approval).",
            parameters = objSchema(
                "path" to strProp("Relative file path inside the workspace."),
                "target" to strProp("Exact existing text to replace (must occur once)."),
                "replacement" to strProp("Replacement text."),
                required = listOf("path", "target", "replacement"),
            ),
        ),
        ToolSpec(
            name = TOOL_SEARCH,
            description = "Search for literal text across files in the local coding workspace.",
            parameters = objSchema(
                "query" to strProp("Text to search for (case-insensitive)."),
                "max_hits" to intProp("Maximum matching lines to return (default: 50)."),
                required = listOf("query"),
            ),
        ),
        ToolSpec(
            name = TOOL_DELETE,
            description = "Delete a file from the local coding workspace (requires user approval).",
            parameters = objSchema(
                "path" to strProp("Relative file path inside the workspace."),
                required = listOf("path"),
            ),
        ),
    )

    override suspend fun run(name: String, args: JsonObject, context: ToolContext): ToolResult = try {
        when (name) {
            TOOL_LIST -> listFiles(args)
            TOOL_READ -> readFile(args)
            TOOL_WRITE -> writeFile(args)
            TOOL_PATCH -> patchFile(args)
            TOOL_SEARCH -> searchText(args)
            TOOL_DELETE -> deleteFile(args)
            else -> fail("unknown coding tool: $name")
        }
    } catch (e: SecurityException) {
        fail("sandbox violation: ${e.message}")
    } catch (e: Exception) {
        fail(e.message ?: e.toString())
    }

    private fun resolveSafe(relativePath: String): File {
        val cleaned = relativePath.trim().trimStart('/')
        if (cleaned.isEmpty()) return canonicalRoot
        val resolved = File(canonicalRoot, cleaned).canonicalFile
        val rootPath = canonicalRoot.path
        if (resolved.path != rootPath && !resolved.path.startsWith(rootPath + File.separator)) {
            throw SecurityException("path escapes workspace sandbox: $relativePath")
        }
        return resolved
    }

    private fun rel(file: File): String =
        file.canonicalFile.relativeTo(canonicalRoot).path.replace(File.separatorChar, '/')

    private fun listFiles(args: JsonObject): ToolResult {
        val sub = args.str("subpath").orEmpty()
        val max = (args.int("max_files") ?: 100).coerceIn(1, 500)
        val dir = resolveSafe(sub)
        if (!dir.exists() || !dir.isDirectory) return fail("directory not found: $sub")
        val items = dir.walkTopDown()
            .filter { it != dir }
            .take(max)
            .map { (if (it.isDirectory) "[dir] " else "") + rel(it) }
            .toList()
        val body = if (items.isEmpty()) "(workspace is empty)" else items.joinToString("\n")
        return ok(body)
    }

    private fun readFile(args: JsonObject): ToolResult {
        val path = args.requireStr("path")
        val file = resolveSafe(path)
        if (!file.exists() || !file.isFile) return fail("file not found: $path")
        if (file.length() > MAX_FILE_BYTES) return fail("file too large (${file.length()} bytes, max $MAX_FILE_BYTES)")
        val lines = file.readLines(Charsets.UTF_8)
        val start = (args.int("start_line") ?: 1).coerceAtLeast(1)
        val end = (args.int("end_line") ?: lines.size).coerceAtMost(lines.size)
        if (start > lines.size && lines.isNotEmpty()) return fail("start_line $start beyond file length ${lines.size}")
        val slice = if (lines.isEmpty()) "" else (start..end).joinToString("\n") { i -> "$i: ${lines[i - 1]}" }
        return ok(slice.ifEmpty { "(empty file)" })
    }

    private suspend fun writeFile(args: JsonObject): ToolResult {
        val path = args.requireStr("path")
        val content = args.requireStr("content")
        val file = resolveSafe(path)
        if (file == canonicalRoot) return fail("cannot overwrite workspace root")
        if (content.length > MAX_FILE_BYTES) return fail("content too large (max $MAX_FILE_BYTES chars)")
        val verb = if (file.exists()) "Overwrite" else "Create"
        val summary = "code_write_file: $verb ${rel(file)} (${content.length} chars)"
        if (!gate.confirm(RiskCategory.CHANGE, summary)) {
            return ToolResult("CANCELLED by user", null, null, null, fact = ActionFact.Declined)
        }
        file.parentFile?.mkdirs()
        file.writeText(content, Charsets.UTF_8)
        return ok("Wrote ${rel(file)} (${content.length} chars)")
    }

    private suspend fun patchFile(args: JsonObject): ToolResult {
        val path = args.requireStr("path")
        val target = args.requireStr("target")
        val replacement = args.requireStr("replacement")
        val file = resolveSafe(path)
        if (!file.exists() || !file.isFile) return fail("file not found: $path")
        if (target.isEmpty()) return fail("target must not be empty")
        val original = file.readText(Charsets.UTF_8)
        val first = original.indexOf(target)
        if (first < 0) return fail("target snippet not found in ${rel(file)}")
        if (original.indexOf(target, first + 1) >= 0) return fail("target snippet is ambiguous (multiple matches) in ${rel(file)}")
        val summary = "code_patch_file: Patch ${rel(file)} (${target.length} → ${replacement.length} chars)"
        if (!gate.confirm(RiskCategory.CHANGE, summary)) {
            return ToolResult("CANCELLED by user", null, null, null, fact = ActionFact.Declined)
        }
        val updated = original.substring(0, first) + replacement + original.substring(first + target.length)
        file.writeText(updated, Charsets.UTF_8)
        return ok("Patched ${rel(file)}")
    }

    private fun searchText(args: JsonObject): ToolResult {
        val query = args.requireStr("query")
        if (query.isEmpty()) return fail("query must not be empty")
        val maxHits = (args.int("max_hits") ?: 50).coerceIn(1, 200)
        val hits = ArrayList<String>()
        val lowerQuery = query.lowercase()
        for (file in canonicalRoot.walkTopDown()) {
            if (hits.size >= maxHits) break
            if (!file.isFile || file.length() > MAX_FILE_BYTES) continue
            val relative = rel(file)
            val lines = runCatching { file.readLines(Charsets.UTF_8) }.getOrNull() ?: continue
            for ((idx, line) in lines.withIndex()) {
                if (line.lowercase().contains(lowerQuery)) {
                    hits += "$relative:${idx + 1}: ${line.take(200)}"
                    if (hits.size >= maxHits) break
                }
            }
        }
        return ok(if (hits.isEmpty()) "No matches for '$query'" else hits.joinToString("\n"))
    }

    private suspend fun deleteFile(args: JsonObject): ToolResult {
        val path = args.requireStr("path")
        val file = resolveSafe(path)
        if (file == canonicalRoot) return fail("cannot delete workspace root")
        if (!file.exists() || !file.isFile) return fail("file not found: $path")
        val summary = "code_delete_file: Delete ${rel(file)}"
        if (!gate.confirm(RiskCategory.DELETE, summary)) {
            return ToolResult("CANCELLED by user", null, null, null, fact = ActionFact.Declined)
        }
        return if (file.delete()) ok("Deleted ${rel(file)}") else fail("could not delete ${rel(file)}")
    }

    private fun ok(text: String) = ToolResult(text, null, null, null, fact = ActionFact.Returned)
    private fun fail(reason: String) = ToolResult("ERROR: $reason", null, null, null, fact = ActionFact.Failed)

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.requireStr(key: String): String =
        str(key) ?: throw ArgException("missing string argument '$key'")

    private fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.content?.toIntOrNull()

    companion object {
        const val TOOL_LIST = "code_list_files"
        const val TOOL_READ = "code_read_file"
        const val TOOL_WRITE = "code_write_file"
        const val TOOL_PATCH = "code_patch_file"
        const val TOOL_SEARCH = "code_search_text"
        const val TOOL_DELETE = "code_delete_file"
        private const val MAX_FILE_BYTES = 256_000

        private fun strProp(desc: String): JsonObject = buildJsonObject {
            put("type", "string")
            put("description", desc)
        }

        private fun intProp(desc: String): JsonObject = buildJsonObject {
            put("type", "integer")
            put("description", desc)
        }

        private fun objSchema(
            vararg props: Pair<String, JsonObject>,
            required: List<String> = emptyList(),
        ): JsonObject = buildJsonObject {
            put("type", "object")
            put("properties", buildJsonObject {
                for ((k, v) in props) put(k, v)
            })
            if (required.isNotEmpty()) {
                put("required", kotlinx.serialization.json.JsonArray(required.map { JsonPrimitive(it) }))
            }
        }
    }
}
