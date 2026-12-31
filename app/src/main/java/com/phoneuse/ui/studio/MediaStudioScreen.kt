package com.phoneuse.ui.studio

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoneuse.app.SettingsStore
import com.phoneuse.i18n.tr
import com.phoneuse.ui.theme.PuSans
import com.phoneuse.ui.theme.ScreenBar
import com.phoneuse.ui.theme.pu
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

/**
 * BYOK Image & Video Generation Studio supporting Gemini Imagen, OpenRouter, Stability AI,
 * and custom Video API endpoints, with one-tap MediaStore gallery saving.
 */
@Composable
fun MediaStudioScreen(
    settings: SettingsStore,
    http: OkHttpClient,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = pu

    val savedProvider by settings.studioProvider.collectAsState("GEMINI_IMAGEN")
    val savedModel by settings.studioModel.collectAsState("")
    val savedOrKey by settings.studioOpenRouterKey.collectAsState("")
    val savedStabKey by settings.studioStabilityKey.collectAsState("")
    val savedVideoEndpoint by settings.studioVideoEndpoint.collectAsState("")
    val savedVideoKey by settings.studioVideoApiKey.collectAsState("")
    val geminiKey by settings.providerKey(com.phoneuse.app.AuthMode.GEMINI).collectAsState("")

    val provider = remember(savedProvider) {
        StudioProvider.entries.firstOrNull { it.name == savedProvider } ?: StudioProvider.GEMINI_IMAGEN
    }

    var prompt by remember { mutableStateOf("") }
    var aspect by remember { mutableStateOf("1:1") }
    var modelDraft by remember(savedModel, provider) { mutableStateOf(savedModel.ifBlank { provider.defaultModel }) }
    var apiKeyDraft by remember(provider, savedOrKey, savedStabKey, savedVideoKey, geminiKey) {
        mutableStateOf(
            when (provider) {
                StudioProvider.GEMINI_IMAGEN -> geminiKey
                StudioProvider.OPENROUTER -> savedOrKey
                StudioProvider.STABILITY -> savedStabKey
                StudioProvider.VIDEO_API -> savedVideoKey
            },
        )
    }
    var videoEndpointDraft by remember(savedVideoEndpoint) { mutableStateOf(savedVideoEndpoint) }
    var loading by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<StudioResult?>(null) }

    Column(modifier.fillMaxSize().background(c.bg)) {
        ScreenBar(tr("Media Studio", "미디어 스튜디오"), onBack)

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(tr("Provider (BYOK)", "제공자 (BYOK)"), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = c.textSub)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StudioProvider.entries.forEach { p ->
                    val selected = p == provider
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) c.primary else c.sunken)
                            .clickable(role = Role.Button) {
                                scope.launch { settings.setStudioProvider(p.name) }
                                modelDraft = p.defaultModel
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(p.label, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = if (selected) c.onPrimary else c.text)
                    }
                }
            }

            StudioField(tr("API key", "API 키"), apiKeyDraft, { apiKeyDraft = it }, password = true)
            StudioField(tr("Model ID", "모델 ID"), modelDraft, { modelDraft = it })
            if (provider == StudioProvider.VIDEO_API) {
                StudioField(tr("Video API endpoint (https://...)", "비디오 API 엔드포인트"), videoEndpointDraft, { videoEndpointDraft = it })
            }

            Text(tr("Aspect ratio", "비율"), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = c.textSub)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("1:1", "16:9", "9:16").forEach { r ->
                    val selected = r == aspect
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) c.accentSoft else c.sunken)
                            .clickable(role = Role.Button) { aspect = r }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Text(r, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = if (selected) c.accentText else c.text2)
                    }
                }
            }

            StudioField(tr("Describe what to generate", "생성할 이미지/영상 설명"), prompt, { prompt = it }, multiline = true)

            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(c.primary)
                    .clickable(enabled = !loading, role = Role.Button) {
                        scope.launch {
                            // Persist BYOK keys & config locally.
                            settings.setStudioModel(modelDraft)
                            when (provider) {
                                StudioProvider.OPENROUTER -> settings.setStudioOpenRouterKey(apiKeyDraft)
                                StudioProvider.STABILITY -> settings.setStudioStabilityKey(apiKeyDraft)
                                StudioProvider.VIDEO_API -> {
                                    settings.setStudioVideoEndpoint(videoEndpointDraft)
                                    settings.setStudioVideoApiKey(apiKeyDraft)
                                }
                                StudioProvider.GEMINI_IMAGEN -> Unit
                            }
                            loading = true
                            result = MediaStudioClient.generate(
                                http = http,
                                provider = provider,
                                apiKey = apiKeyDraft,
                                prompt = prompt,
                                model = modelDraft,
                                aspectRatio = aspect,
                                videoEndpoint = videoEndpointDraft,
                            )
                            loading = false
                        }
                    }
                    .padding(vertical = 13.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (loading) {
                    CircularProgressIndicator(color = c.onPrimary, strokeWidth = 2.dp, modifier = Modifier.height(20.dp))
                } else {
                    Text(
                        if (provider == StudioProvider.VIDEO_API) tr("Generate video", "비디오 생성") else tr("Generate image", "이미지 생성"),
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = c.onPrimary,
                    )
                }
            }

            when (val r = result) {
                is StudioResult.ImageBytes -> {
                    val bmp = remember(r.bytes) { BitmapFactory.decodeByteArray(r.bytes, 0, r.bytes.size) }
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = tr("Generated image", "생성된 이미지"),
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)),
                        )
                    }
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.accentSoft)
                            .clickable(role = Role.Button) {
                                val ok = MediaStudioClient.saveImageToGallery(context, r.bytes, r.mimeType)
                                Toast.makeText(
                                    context,
                                    if (ok) tr("Saved to Pictures/KAIRO", "갤러리(Pictures/KAIRO)에 저장했어요") else tr("Could not save image", "이미지 저장에 실패했어요"),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Text(tr("Save to Gallery", "갤러리에 저장"), fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = c.accentText)
                    }
                }
                is StudioResult.VideoUrl -> {
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.surface).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(tr("Video response", "비디오 응답"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                        Text(r.url, fontSize = 12.sp, color = c.text2)
                        if (r.url.startsWith("http")) {
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.accentSoft)
                                    .clickable(role = Role.Button) {
                                        scope.launch {
                                            val ok = MediaStudioClient.saveVideoUrlToGallery(context, http, r.url)
                                            Toast.makeText(
                                                context,
                                                if (ok) tr("Saved video to Movies/KAIRO", "갤러리(Movies/KAIRO)에 저장했어요") else tr("Could not save video", "비디오 저장에 실패했어요"),
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                            ) {
                                Text(tr("Save Video to Gallery", "비디오 갤러리 저장"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.accentText)
                            }
                        }
                    }
                }
                is StudioResult.Failure -> {
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.dangerSoft).padding(12.dp)) {
                        Text(r.message, fontSize = 12.5.sp, color = c.danger)
                    }
                }
                null -> Unit
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun StudioField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    password: Boolean = false,
    multiline: Boolean = false,
) {
    val c = pu
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.textSub)
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = if (multiline) 84.dp else 44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(c.sunken)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = !multiline,
                visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
                textStyle = TextStyle(fontFamily = PuSans, fontSize = 13.5.sp, color = c.text),
                cursorBrush = SolidColor(c.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
