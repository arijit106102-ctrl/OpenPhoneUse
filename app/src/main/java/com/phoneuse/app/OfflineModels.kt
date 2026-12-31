package com.phoneuse.app

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap

/** Metadata for a compact GGUF model that can be downloaded directly to app storage. */
data class OfflineModelSpec(
    val id: String,
    val name: String,
    val fileName: String,
    val approxSizeLabel: String,
    val approxBytes: Long,
    val downloadUrl: String,
    val description: String,
)

sealed interface OfflineDownloadState {
    data object NotDownloaded : OfflineDownloadState
    data class Downloading(val bytesRead: Long, val totalBytes: Long) : OfflineDownloadState {
        val progress: Float get() = if (totalBytes > 0) (bytesRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    }
    data class Ready(val sizeBytes: Long) : OfflineDownloadState
    data class Failed(val message: String) : OfflineDownloadState
}

/**
 * Manages compact GGUF offline models inside [modelsDir] with streaming download, progress tracking,
 * cancellation, deletion, and helper constant for connecting to a local/loopback inference server.
 */
class OfflineModelManager(
    val modelsDir: File,
    private val http: OkHttpClient,
) {
    constructor(context: Context, http: OkHttpClient) : this(File(context.filesDir, "offline_models"), http)

    private val jobs = ConcurrentHashMap<String, Job>()
    private val _states = MutableStateFlow<Map<String, OfflineDownloadState>>(emptyMap())
    val states: StateFlow<Map<String, OfflineDownloadState>> = _states.asStateFlow()

    private val _customModels = MutableStateFlow<List<OfflineModelSpec>>(emptyList())
    val customModels: StateFlow<List<OfflineModelSpec>> = _customModels.asStateFlow()

    init {
        refresh()
    }

    fun fileFor(spec: OfflineModelSpec): File = File(modelsDir, spec.fileName)

    fun refresh() {
        val catalogFileNames = CATALOG.mapTo(HashSet()) { it.fileName }
        val updated = CATALOG.associate { spec ->
            val f = fileFor(spec)
            spec.id to if (f.exists() && f.length() > 0L) {
                OfflineDownloadState.Ready(f.length())
            } else {
                _states.value[spec.id]?.takeIf { it is OfflineDownloadState.Downloading }
                    ?: OfflineDownloadState.NotDownloaded
            }
        }
        _states.value = updated

        val extras = modelsDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".gguf", ignoreCase = true) && it.name !in catalogFileNames }
            ?.sortedBy { it.name.lowercase() }
            ?.map { f ->
                OfflineModelSpec(
                    id = "custom:${f.name}",
                    name = f.nameWithoutExtension,
                    fileName = f.name,
                    approxSizeLabel = formatBytes(f.length()),
                    approxBytes = f.length(),
                    downloadUrl = "",
                    description = "Imported custom GGUF model",
                )
            }
            .orEmpty()
        _customModels.value = extras
    }

    /**
     * Copies a user-selected .gguf file stream into [modelsDir], validating the sanitized filename
     * and checking the 4-byte "GGUF" magic header when available.
     */
    suspend fun importCustomGguf(
        displayName: String,
        input: java.io.InputStream,
    ): Result<OfflineModelSpec> = withContext(Dispatchers.IO) {
        runCatching {
            if (!modelsDir.exists()) modelsDir.mkdirs()
            val sanitized = sanitizeFileName(displayName)
            val temp = File(modelsDir, "$sanitized.part")
            val dest = File(modelsDir, sanitized)
            var total = 0L
            val header = ByteArray(4)
            var headerLen = 0
            try {
                FileOutputStream(temp).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        if (headerLen < 4) {
                            val copy = minOf(4 - headerLen, n)
                            System.arraycopy(buf, 0, header, headerLen, copy)
                            headerLen += copy
                        }
                        out.write(buf, 0, n)
                        total += n
                    }
                }
                if (total <= 0L) error("Selected file is empty")
                if (headerLen == 4 && !isValidGgufHeader(header)) {
                    error("Not a valid GGUF file (missing GGUF magic header)")
                }
                if (dest.exists()) dest.delete()
                if (!temp.renameTo(dest)) {
                    temp.copyTo(dest, overwrite = true)
                    temp.delete()
                }
            } catch (e: Exception) {
                temp.delete()
                throw e
            }
            refresh()
            OfflineModelSpec(
                id = "custom:${dest.name}",
                name = dest.nameWithoutExtension,
                fileName = dest.name,
                approxSizeLabel = formatBytes(dest.length()),
                approxBytes = dest.length(),
                downloadUrl = "",
                description = "Imported custom GGUF model",
            )
        }
    }

    fun deleteCustom(fileName: String): Boolean {
        val safe = sanitizeFileName(fileName)
        val ok = File(modelsDir, safe).let { !it.exists() || it.delete() }
        refresh()
        return ok
    }

    suspend fun download(spec: OfflineModelSpec) = withContext(Dispatchers.IO) {
        if (!modelsDir.exists()) modelsDir.mkdirs()
        val dest = fileFor(spec)
        val temp = File(modelsDir, "${spec.fileName}.part")
        coroutineScope {
            val job = coroutineContext[Job]
            if (job != null) jobs[spec.id] = job
            _states.update { it + (spec.id to OfflineDownloadState.Downloading(0L, spec.approxBytes)) }
            try {
                val request = Request.Builder().url(spec.downloadUrl).build()
                http.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("HTTP ${resp.code}")
                    }
                    val body = resp.body
                    val total = body.contentLength().takeIf { it > 0L } ?: spec.approxBytes
                    var readTotal = 0L
                    val buf = ByteArray(64 * 1024)
                    var lastEmit = 0L
                    body.byteStream().use { input ->
                        FileOutputStream(temp).use { out ->
                            while (true) {
                                ensureActive()
                                val n = input.read(buf)
                                if (n <= 0) break
                                out.write(buf, 0, n)
                                readTotal += n
                                val now = System.currentTimeMillis()
                                if (now - lastEmit > 150L || readTotal >= total) {
                                    lastEmit = now
                                    _states.update { it + (spec.id to OfflineDownloadState.Downloading(readTotal, total)) }
                                }
                            }
                        }
                    }
                }
                if (dest.exists()) dest.delete()
                if (!temp.renameTo(dest)) {
                    temp.copyTo(dest, overwrite = true)
                    temp.delete()
                }
                _states.update { it + (spec.id to OfflineDownloadState.Ready(dest.length())) }
            } catch (e: CancellationException) {
                temp.delete()
                _states.update { it + (spec.id to OfflineDownloadState.NotDownloaded) }
                throw e
            } catch (e: Exception) {
                temp.delete()
                _states.update { it + (spec.id to OfflineDownloadState.Failed(e.message ?: "Download failed")) }
            } finally {
                jobs.remove(spec.id)
            }
        }
    }

    fun cancel(specId: String) {
        jobs.remove(specId)?.cancel()
    }

    fun delete(spec: OfflineModelSpec): Boolean {
        cancel(spec.id)
        val ok = fileFor(spec).let { !it.exists() || it.delete() }
        File(modelsDir, "${spec.fileName}.part").delete()
        refresh()
        return ok
    }

    companion object {
        const val LOCAL_ENDPOINT_URL = "http://127.0.0.1:8080/v1/"

        val CATALOG: List<OfflineModelSpec> = listOf(
            OfflineModelSpec(
                id = "qwen2.5-1.5b-q4_k_m",
                name = "Qwen 2.5 1.5B Instruct (Q4_K_M)",
                fileName = "qwen2.5-1.5b-instruct-q4_k_m.gguf",
                approxSizeLabel = "~1.0 GB",
                approxBytes = 1_050_000_000L,
                downloadUrl = "https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/qwen2.5-1.5b-instruct-q4_k_m.gguf",
                description = "Fast, lightweight model ideal for budget phones and quick local commands.",
            ),
            OfflineModelSpec(
                id = "qwen2.5-3b-q4_k_m",
                name = "Qwen 2.5 3B Instruct (Q4_K_M)",
                fileName = "qwen2.5-3b-instruct-q4_k_m.gguf",
                approxSizeLabel = "~1.9 GB",
                approxBytes = 1_980_000_000L,
                downloadUrl = "https://huggingface.co/Qwen/Qwen2.5-3B-Instruct-GGUF/resolve/main/qwen2.5-3b-instruct-q4_k_m.gguf",
                description = "Stronger reasoning & tool-calling quality for mid/high-end devices.",
            ),
            OfflineModelSpec(
                id = "llama-3.2-1b-q4_k_m",
                name = "Llama 3.2 1B Instruct (Q4_K_M)",
                fileName = "Llama-3.2-1B-Instruct-Q4_K_M.gguf",
                approxSizeLabel = "~0.8 GB",
                approxBytes = 810_000_000L,
                downloadUrl = "https://huggingface.co/bartowski/Llama-3.2-1B-Instruct-GGUF/resolve/main/Llama-3.2-1B-Instruct-Q4_K_M.gguf",
                description = "Ultra-compact model with very low RAM footprint.",
            ),
        )

        /** Checks the standard 4-byte ASCII magic header "GGUF". */
        fun isValidGgufHeader(header: ByteArray): Boolean =
            header.size >= 4 &&
                header[0] == 'G'.code.toByte() &&
                header[1] == 'G'.code.toByte() &&
                header[2] == 'U'.code.toByte() &&
                header[3] == 'F'.code.toByte()

        fun sanitizeFileName(raw: String): String {
            val base = raw.substringAfterLast('/').substringAfterLast('\\')
                .replace(Regex("""[^A-Za-z0-9._-]"""), "_")
                .trim('_')
                .ifEmpty { "custom_model.gguf" }
            return if (base.endsWith(".gguf", ignoreCase = true)) base else "$base.gguf"
        }

        fun formatBytes(bytes: Long): String = when {
            bytes >= 1_000_000_000L -> "%.2f GB".format(bytes / 1_000_000_000.0)
            bytes >= 1_000_000L -> "%.1f MB".format(bytes / 1_000_000.0)
            bytes >= 1_000L -> "%.0f KB".format(bytes / 1_000.0)
            else -> "$bytes B"
        }
    }
}
