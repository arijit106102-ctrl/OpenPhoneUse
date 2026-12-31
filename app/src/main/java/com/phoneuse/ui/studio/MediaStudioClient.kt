package com.phoneuse.ui.studio

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

enum class StudioProvider(val label: String, val defaultModel: String) {
    GEMINI_IMAGEN("Gemini Imagen", "imagen-3.0-generate-002"),
    OPENROUTER("OpenRouter", "black-forest-labs/flux-1.1-pro"),
    STABILITY("Stability AI", "stable-image-core"),
    VIDEO_API("Video API", "default-video-model"),
}

sealed interface StudioResult {
    data class ImageBytes(val bytes: ByteArray, val mimeType: String = "image/png") : StudioResult
    data class VideoUrl(val url: String) : StudioResult
    data class Failure(val message: String) : StudioResult
}

/**
 * BYOK client supporting Gemini Imagen, OpenRouter image generation, Stability AI Core,
 * and configurable Video API endpoints, plus scoped-storage MediaStore gallery saving.
 */
object MediaStudioClient {
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    suspend fun generate(
        http: OkHttpClient,
        provider: StudioProvider,
        apiKey: String,
        prompt: String,
        model: String,
        aspectRatio: String,
        videoEndpoint: String = "",
    ): StudioResult = withContext(Dispatchers.IO) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) return@withContext StudioResult.Failure("Please enter a prompt.")
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) return@withContext StudioResult.Failure("Please add your ${provider.label} API key first.")
        val effectiveModel = model.trim().ifEmpty { provider.defaultModel }

        runCatching {
            when (provider) {
                StudioProvider.GEMINI_IMAGEN -> generateGeminiImagen(http, cleanKey, cleanPrompt, effectiveModel, aspectRatio)
                StudioProvider.OPENROUTER -> generateOpenRouter(http, cleanKey, cleanPrompt, effectiveModel)
                StudioProvider.STABILITY -> generateStability(http, cleanKey, cleanPrompt, aspectRatio)
                StudioProvider.VIDEO_API -> generateVideo(http, cleanKey, cleanPrompt, effectiveModel, aspectRatio, videoEndpoint.trim())
            }
        }.getOrElse { e ->
            StudioResult.Failure(e.message ?: "Generation failed (${e.javaClass.simpleName}).")
        }
    }

    private fun generateGeminiImagen(
        http: OkHttpClient,
        apiKey: String,
        prompt: String,
        model: String,
        aspectRatio: String,
    ): StudioResult {
        val body = JSONObject().apply {
            put("instances", JSONArray().put(JSONObject().put("prompt", prompt)))
            put(
                "parameters",
                JSONObject()
                    .put("sampleCount", 1)
                    .put("aspectRatio", aspectRatio),
            )
        }
        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$model:predict?key=$apiKey")
            .post(body.toString().toRequestBody(JSON_MEDIA))
            .build()
        http.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) return StudioResult.Failure("Gemini Imagen HTTP ${resp.code}: ${raw.take(240)}")
            val pred = JSONObject(raw).optJSONArray("predictions")?.optJSONObject(0)
                ?: return StudioResult.Failure("No image returned from Gemini Imagen.")
            val b64 = pred.optString("bytesBase64Encoded")
            if (b64.isBlank()) return StudioResult.Failure("Missing image bytes in Gemini Imagen response.")
            val mime = pred.optString("mimeType").ifBlank { "image/png" }
            return StudioResult.ImageBytes(Base64.decode(b64, Base64.DEFAULT), mime)
        }
    }

    private fun generateOpenRouter(
        http: OkHttpClient,
        apiKey: String,
        prompt: String,
        model: String,
    ): StudioResult {
        val body = JSONObject().apply {
            put("model", model)
            put("prompt", prompt)
            put("n", 1)
            put("response_format", "b64_json")
        }
        val req = Request.Builder()
            .url("https://openrouter.ai/api/v1/images/generations")
            .header("Authorization", "Bearer $apiKey")
            .post(body.toString().toRequestBody(JSON_MEDIA))
            .build()
        http.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) return StudioResult.Failure("OpenRouter HTTP ${resp.code}: ${raw.take(240)}")
            val item = JSONObject(raw).optJSONArray("data")?.optJSONObject(0)
                ?: return StudioResult.Failure("No image returned from OpenRouter.")
            val b64 = item.optString("b64_json")
            if (b64.isNotBlank()) return StudioResult.ImageBytes(Base64.decode(b64, Base64.DEFAULT), "image/png")
            val url = item.optString("url")
            if (url.isNotBlank()) {
                val imgReq = Request.Builder().url(url).get().build()
                http.newCall(imgReq).execute().use { dl ->
                    val bytes = dl.body?.bytes() ?: return StudioResult.Failure("Empty image download from OpenRouter.")
                    return StudioResult.ImageBytes(bytes, dl.header("Content-Type") ?: "image/png")
                }
            }
            return StudioResult.Failure("OpenRouter response had neither b64_json nor url.")
        }
    }

    private fun generateStability(
        http: OkHttpClient,
        apiKey: String,
        prompt: String,
        aspectRatio: String,
    ): StudioResult {
        val form = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("prompt", prompt)
            .addFormDataPart("aspect_ratio", aspectRatio)
            .addFormDataPart("output_format", "png")
            .build()
        val req = Request.Builder()
            .url("https://api.stability.ai/v2beta/stable-image/generate/core")
            .header("Authorization", "Bearer $apiKey")
            .header("Accept", "image/*")
            .post(form)
            .build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val err = resp.body?.string().orEmpty()
                return StudioResult.Failure("Stability HTTP ${resp.code}: ${err.take(240)}")
            }
            val bytes = resp.body?.bytes() ?: return StudioResult.Failure("Empty response from Stability.")
            return StudioResult.ImageBytes(bytes, resp.header("Content-Type") ?: "image/png")
        }
    }

    private fun generateVideo(
        http: OkHttpClient,
        apiKey: String,
        prompt: String,
        model: String,
        aspectRatio: String,
        endpoint: String,
    ): StudioResult {
        if (endpoint.isBlank() || (!endpoint.startsWith("https://") && !endpoint.startsWith("http://"))) {
            return StudioResult.Failure("Enter a valid Video API endpoint URL (https://...).")
        }
        val body = JSONObject().apply {
            put("model", model)
            put("prompt", prompt)
            put("aspect_ratio", aspectRatio)
        }
        val req = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer $apiKey")
            .post(body.toString().toRequestBody(JSON_MEDIA))
            .build()
        http.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) return StudioResult.Failure("Video API HTTP ${resp.code}: ${raw.take(240)}")
            val json = runCatching { JSONObject(raw) }.getOrNull()
            val videoUrl = json?.optString("video_url").orEmpty()
                .ifBlank { json?.optString("url").orEmpty() }
                .ifBlank { json?.optJSONArray("data")?.optJSONObject(0)?.optString("url").orEmpty() }
            if (videoUrl.isNotBlank()) return StudioResult.VideoUrl(videoUrl)
            return StudioResult.VideoUrl(raw.take(300))
        }
    }

    fun saveImageToGallery(context: Context, bytes: ByteArray, mimeType: String = "image/png"): Boolean {
        val ext = if (mimeType.contains("jpeg") || mimeType.contains("jpg")) "jpg" else "png"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "kairo_studio_${System.currentTimeMillis()}.$ext")
            put(MediaStore.Images.Media.MIME_TYPE, mimeType)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/KAIRO")
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        return runCatching {
            resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return false
            true
        }.getOrDefault(false)
    }

    suspend fun saveVideoUrlToGallery(context: Context, http: OkHttpClient, url: String): Boolean =
        withContext(Dispatchers.IO) {
            if (!url.startsWith("http://") && !url.startsWith("https://")) return@withContext false
            val req = Request.Builder().url(url).get().build()
            runCatching {
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext false
                    val bytes = resp.body?.bytes() ?: return@withContext false
                    val values = ContentValues().apply {
                        put(MediaStore.Video.Media.DISPLAY_NAME, "kairo_studio_${System.currentTimeMillis()}.mp4")
                        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                        put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/KAIRO")
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext false
                    resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return@withContext false
                    true
                }
            }.getOrDefault(false)
        }
}
