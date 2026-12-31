package com.phoneuse.ui.settings

import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoneuse.app.AuthMode
import com.phoneuse.app.OfflineDownloadState
import com.phoneuse.app.OfflineModelManager
import com.phoneuse.app.SettingsStore
import com.phoneuse.i18n.tr
import com.phoneuse.ui.theme.ButtonKind
import com.phoneuse.ui.theme.PuButton
import com.phoneuse.ui.theme.pu
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

/**
 * Settings screen to download, track progress, import custom .gguf files, delete, and select compact GGUF models
 * and point inference at the local loopback endpoint (`http://127.0.0.1:8080/v1/`).
 */
@Composable
internal fun OfflineModelsPage(
    settings: SettingsStore,
    http: OkHttpClient,
    onAccountChanged: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val manager = remember(context, http) { OfflineModelManager(context, http) }
    val states by manager.states.collectAsState()
    val customModels by manager.customModels.collectAsState()
    var importing by remember { mutableStateOf(false) }
    val c = pu

    val ggufPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            importing = true
            val displayName = resolveDisplayName(context, uri) ?: "custom_model.gguf"
            val result = context.contentResolver.openInputStream(uri)?.use { stream ->
                manager.importCustomGguf(displayName, stream)
            } ?: Result.failure(IllegalStateException("Unable to open selected file"))
            importing = false
            result.onSuccess { spec ->
                Toast.makeText(
                    context,
                    tr("Imported ${spec.fileName}", "${spec.fileName} 가져옴"),
                    Toast.LENGTH_SHORT,
                ).show()
            }.onFailure { err ->
                Toast.makeText(
                    context,
                    err.message ?: tr("Import failed", "가져오기 실패"),
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    SettingsPage(tr("Offline models", "오프라인 모델"), onBack, modifier) {
        Note(
            tr(
                "Download compact GGUF models or import your own .gguf file directly into app storage. Tap 'Use local endpoint' to connect them to http://127.0.0.1:8080/v1/ (e.g., llama.cpp or Termux server).",
                "경량 GGUF 모델을 내려받거나 보유한 .gguf 파일을 앱 저장공간으로 직접 가져올 수 있어요. '로컬 연결'을 눌러 http://127.0.0.1:8080/v1/ 서버와 연결하세요.",
            ),
        )
        Section(tr("Import local model", "커스텀 모델 가져오기"))
        PuButton(
            text = if (importing) tr("Importing .gguf…", ".gguf 가져오는 중…") else tr("Import Custom .gguf File", "커스텀 .gguf 파일 가져오기"),
            onClick = { ggufPicker.launch(arrayOf("*/*")) },
            modifier = Modifier.fillMaxWidth(),
            kind = ButtonKind.OUTLINE,
            enabled = !importing,
            loading = importing,
        )
        if (customModels.isNotEmpty()) {
            Section(tr("Imported models", "가져온 모델"))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (spec in customModels) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(c.surface)
                            .border(1.dp, c.line, RoundedCornerShape(18.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(spec.name, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                                Text(spec.fileName, fontSize = 12.sp, color = c.textSub)
                            }
                            Text(spec.approxSizeLabel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.accentText)
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        ) {
                            PillAction(tr("Delete", "삭제"), danger = true) {
                                manager.deleteCustom(spec.fileName)
                            }
                            PillAction(tr("Use local endpoint", "로컬 연결"), primary = true) {
                                scope.launch {
                                    settings.saveCompatibleServer(OfflineModelManager.LOCAL_ENDPOINT_URL, "")
                                    settings.useModel(AuthMode.COMPATIBLE, spec.fileName)
                                    onAccountChanged()
                                    Toast.makeText(
                                        context,
                                        tr("Connected to ${OfflineModelManager.LOCAL_ENDPOINT_URL}", "로컬 엔드포인트로 연결됨"),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            }
                        }
                    }
                }
            }
        }
        Section(tr("Compact GGUF catalog", "추천 GGUF 모델"))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (spec in OfflineModelManager.CATALOG) {
                val state = states[spec.id] ?: OfflineDownloadState.NotDownloaded
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(c.surface)
                        .border(1.dp, c.line, RoundedCornerShape(18.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(spec.name, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                            Text(spec.description, fontSize = 12.sp, color = c.textSub)
                        }
                        Text(spec.approxSizeLabel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.accentText)
                    }

                    when (state) {
                        is OfflineDownloadState.NotDownloaded -> {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                PillAction(tr("Download", "다운로드"), primary = true) {
                                    scope.launch { manager.download(spec) }
                                }
                            }
                        }
                        is OfflineDownloadState.Downloading -> {
                            LinearProgressIndicator(
                                progress = { state.progress },
                                modifier = Modifier.fillMaxWidth(),
                                color = c.accent,
                                trackColor = c.bubble,
                            )
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "${OfflineModelManager.formatBytes(state.bytesRead)} / ${OfflineModelManager.formatBytes(state.totalBytes)}",
                                    fontSize = 12.sp,
                                    color = c.textSub,
                                )
                                PillAction(tr("Cancel", "취소"), danger = true) {
                                    manager.cancel(spec.id)
                                }
                            }
                        }
                        is OfflineDownloadState.Ready -> {
                            Text(
                                tr("Downloaded · ${OfflineModelManager.formatBytes(state.sizeBytes)}", "저장됨 · ${OfflineModelManager.formatBytes(state.sizeBytes)}"),
                                fontSize = 12.sp,
                                color = c.success,
                                fontWeight = FontWeight.Medium,
                            )
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                            ) {
                                PillAction(tr("Delete", "삭제"), danger = true) {
                                    manager.delete(spec)
                                }
                                PillAction(tr("Use local endpoint", "로컬 연결"), primary = true) {
                                    scope.launch {
                                        settings.saveCompatibleServer(OfflineModelManager.LOCAL_ENDPOINT_URL, "")
                                        settings.useModel(AuthMode.COMPATIBLE, spec.fileName)
                                        onAccountChanged()
                                        Toast.makeText(
                                            context,
                                            tr("Connected to ${OfflineModelManager.LOCAL_ENDPOINT_URL}", "로컬 엔드포인트로 연결됨"),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                            }
                        }
                        is OfflineDownloadState.Failed -> {
                            Text(tr("Failed: ${state.message}", "실패: ${state.message}"), fontSize = 12.sp, color = c.danger)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                PillAction(tr("Retry", "다시 시도"), primary = true) {
                                    scope.launch { manager.download(spec) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PillAction(
    label: String,
    primary: Boolean = false,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val c = pu
    val bg = when {
        danger -> c.dangerSoft
        primary -> c.primary
        else -> c.bubble
    }
    val fg = when {
        danger -> c.danger
        primary -> c.onPrimary
        else -> c.text
    }
    Box(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(label, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = fg)
    }
}

private fun resolveDisplayName(context: android.content.Context, uri: Uri): String? =
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment
