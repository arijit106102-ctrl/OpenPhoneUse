package com.phoneuse.ui.settings

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoneuse.BuildConfig
import com.phoneuse.agent.AnswerLength
import com.phoneuse.agent.Personalization
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import com.phoneuse.app.AccentPreset
import com.phoneuse.app.ControlSpeed
import com.phoneuse.app.FontSize
import com.phoneuse.app.QuietHours
import com.phoneuse.app.SettingsStore
import com.phoneuse.app.ThemeMode
import com.phoneuse.i18n.tr
import com.phoneuse.ui.chat.DeleteDialog
import com.phoneuse.ui.theme.BodyText
import com.phoneuse.ui.theme.MonoStyle
import com.phoneuse.ui.theme.PuDialog
import com.phoneuse.ui.theme.PuIcons
import com.phoneuse.ui.theme.Segmented
import com.phoneuse.ui.theme.glowGradient
import com.phoneuse.ui.theme.pu
import kotlinx.coroutines.launch

/** "맞춤 설정": how it talks to you and what it knows about you. Memory has its own tab. */
@Composable
internal fun PersonalPage(settings: SettingsStore, memory: MemorySettings, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var styleDialog by remember { mutableStateOf(false) }
    var aboutDialog by remember { mutableStateOf(false) }
    SettingsPage(tr("Personalization", "맞춤 설정"), onBack, modifier) {
        Section(tr("How it talks", "말하는 방식"))
        Group {
            NavRow(PuIcons.Chat, tr("Tone and name", "말투와 호칭"), null, sub = styleSummary(memory.personalization), onClick = { styleDialog = true }, first = true, anchor = "personal.style")
            NavRow(
                PuIcons.Person, tr("Tell me about you", "나에 대해 알려주기"), null,
                sub = memory.personalization.about.trim().ifEmpty { tr("Job, where you live, interests", "직업, 사는 곳, 관심사") },
                onClick = { aboutDialog = true }, anchor = "personal.about",
            )
        }
    }
    if (styleDialog) StyleDialog(memory.personalization, onSave = { p -> scope.launch { settings.setPersonalization(p) } }, onDismiss = { styleDialog = false })
    if (aboutDialog) AboutDialog(memory.personalization.about, onSave = { text ->
        scope.launch { settings.setPersonalization(memory.personalization.copy(about = text)) }
    }, onDismiss = { aboutDialog = false })
}

/** "폰 조작": what always asks, what asks unless turned off, the side button and the speed. */
@Composable
internal fun PhoneControlPage(settings: SettingsStore, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val confirmSend by settings.confirmSend.collectAsState(true)
    val confirmChange by settings.confirmChange.collectAsState(true)
    val assistAction by settings.assistAction.collectAsState(SettingsStore.DEFAULT_ASSIST_ACTION)
    val speed by settings.controlSpeed.collectAsState(ControlSpeed.NORMAL)
    val floatingBubble by settings.floatingBubble.collectAsState(false)
    var choice by remember { mutableStateOf<Choice?>(null) }
    SettingsPage(tr("Phone control", "폰 조작"), onBack, modifier) {
        Section(tr("Always protected", "항상 보호"))
        Group {
            // Money, security and deletion strictly always show the blocking confirmation popup.
            LockRow(PuIcons.Card, tr("Confirm before payments and transfers (MONEY)", "결제 · 송금 전 확인 (MONEY)"), first = true, anchor = "control.locks")
            LockRow(PuIcons.Lock, tr("Confirm before passwords and security (SECURITY)", "비밀번호 · 보안 전 확인 (SECURITY)"))
            LockRow(PuIcons.Trash, tr("Confirm before deleting (DELETE)", "삭제 전 확인 (DELETE)"))
        }
        Section(tr("Asks first", "먼저 물어보기"))
        Group {
            SwitchRow(
                PuIcons.Plane, tr("Confirm before sending (SEND)", "메시지 보내기 전 확인 (SEND)"),
                tr("Shows the blocking popup before sending messages, mail, calling, or posting. On by default. Off: still confirms in tasks that read SMS or outside content", "메시지·메일·전화·게시 전에 차단 확인 팝업을 띄워요. 기본값은 켜짐이며, 꺼도 문자(SMS)나 외부 내용을 읽은 작업에서는 확인해요"),
                confirmSend, first = true, anchor = "control.confirmSend",
            ) { v -> scope.launch { settings.setConfirmSend(v) } }
            SwitchRow(
                PuIcons.Gear, tr("Confirm before changes (CHANGE)", "설정 · 상태 변경 전 확인 (CHANGE)"),
                tr("Shows the blocking popup before changing alarms, wallpaper, or device/app settings. On by default.", "알람·배경화면·기기 및 앱 설정을 바꾸기 전에 차단 확인 팝업을 띄워요. 기본값은 켜짐이에요."),
                confirmChange, anchor = "control.confirmChange",
            ) { v -> scope.launch { settings.setConfirmChange(v) } }
        }
        Section(tr("Control", "조작"))
        Group {
            NavRow(PuIcons.Bolt, tr("Execution speed", "조작 속도"), label(SPEED_LABELS, speed), onClick = { choice = Choice.SPEED }, first = true, anchor = "control.speed")
            SwitchRow(
                PuIcons.Chat, tr("Floating Buddy bubble", "플로팅 버디 버블"),
                tr("Keeps a draggable Buddy bubble over other apps with quick voice, text prompt, speed toggle, and stop controls.", "다른 앱 위에 드래그 가능한 버디 버블을 띄워 음성·텍스트·속도 전환·중지를 빠르게 써요."),
                floatingBubble, anchor = "control.floatingBubble",
            ) { v -> scope.launch { settings.setFloatingBubble(v) } }
            NavRow(PuIcons.Phone, tr("Press and hold side button", "측면 버튼 길게 누르기"), label(ASSIST_LABELS, assistAction), onClick = { choice = Choice.ASSIST }, anchor = "control.assist")
            val elderAutoFix by settings.elderAutoFixMode.collectAsState(false)
            SwitchRow(
                PuIcons.Spark,
                tr("Elder-Friendly Auto-Fix Mode", "어르신 친화 자동 해결 모드"),
                tr("Automatically fixes 3-button nav vs gestures, volume, brightness, font size, and Wi-Fi from simple Bengali, Hindi, or English requests.", "간단한 벵골어·힌디어·영어 요청으로 3버튼 네비게이션, 볼륨, 밝기, 글자 크기, Wi-Fi를 자동 해결해요."),
                elderAutoFix,
                anchor = "control.elderAutoFix",
            ) { v -> scope.launch { settings.setElderAutoFixMode(v) } }
        }
    }
    when (choice) {
        Choice.ASSIST -> ChoiceDialog(
            tr("Press and hold side button", "측면 버튼 길게 누르기"), ASSIST_LABELS, assistAction, { choice = null },
            note = tr("‘Ideas for this screen’ sends the screen to a light model, which suggests things to do. Nothing happens before you press.", "‘이 화면으로 할 일’은 지금 화면을 가벼운 모델에 보내 할 만한 일을 골라 줘요. 누르기 전에는 아무것도 하지 않아요."),
        ) { v -> scope.launch { settings.setAssistAction(v) } }
        Choice.SPEED -> ChoiceDialog(
            tr("Execution speed", "조작 속도"), SPEED_LABELS, speed, { choice = null },
            note = tr("Fast: shorter wait caps. Medium: balanced default. Slow (Low-end): longer settle waits, lighter screenshots, and reduced animations for budget phones.", "빠르게: 짧은 대기 시간. 보통: 균형 잡힌 기본값. 천천히 (저사양): 더 긴 화면 안정 대기, 가벼운 스크린샷, 애니메이션 축소."),
        ) { v -> scope.launch { settings.setControlSpeed(v) } }
        else -> Unit
    }
}

/** "알림": quiet hours, and the system's switches for this app's notifications. */
@Composable
internal fun NotificationsPage(settings: SettingsStore, resumeTick: Int, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val quiet by settings.quietHours.collectAsState(QuietHours())
    val proactive by settings.proactiveNotifications.collectAsState(false)
    var quietDialog by remember { mutableStateOf(false) }
    val allowed = remember(resumeTick) { Permissions.status(context, PermissionKey.NOTIFICATIONS).granted }
    val reading = remember(resumeTick) { Permissions.status(context, PermissionKey.NOTIFICATION_ACCESS).granted }
    SettingsPage(tr("Notifications", "알림"), onBack, modifier) {
        Group(Modifier.padding(top = 6.dp)) {
            NavRow(PuIcons.Bell, tr("Notification settings", "알림 설정"), if (allowed) tr("On", "켜짐") else tr("Off", "꺼짐"), dot = if (allowed) pu.success else pu.accentText,
                sub = tr("Sound, vibration and which kinds arrive", "소리, 진동, 받을 알림 종류"), onClick = { Permissions.open(context, PermissionKey.NOTIFICATIONS) }, first = true, anchor = "notify.system")
            NavRow(PuIcons.Clock, tr("Quiet hours", "방해하지 않는 시간"), quietLabel(quiet), onClick = { quietDialog = true }, mono = quiet.on, anchor = "notify.quiet")
            NavRow(PuIcons.Lines, tr("Notification access", "알림 읽기"), if (reading) tr("Allowed", "허용됨") else tr("Off", "꺼짐"),
                sub = tr("Summaries of the notifications you get", "받은 알림 요약"), onClick = { Permissions.open(context, PermissionKey.NOTIFICATION_ACCESS) })
            SwitchRow(
                PuIcons.Spark,
                tr("Proactive notification alerts", "능동형 중요 알림 안내"),
                tr("Reads important incoming notifications and always asks your confirmation before taking any action.", "중요한 알림을 감지하고 작업을 실행하기 전에 항상 먼저 확인을 요청해요."),
                proactive,
                anchor = "notify.proactive",
            ) { v -> scope.launch { settings.setProactiveNotifications(v) } }
        }
    }
    if (quietDialog) ChoiceDialog(
        tr("Quiet hours", "방해하지 않는 시간"), QUIET_OPTIONS.map { it to quietLabel(it) }, if (quiet.on) quiet else QUIET_OPTIONS.first(), { quietDialog = false },
        note = tr("During this time, KAIRO notifications arrive without sound or vibration.", "이 시간에는 KAIRO 알림이 소리와 진동 없이 와요."),
    ) { v -> scope.launch { settings.setQuietHours(v) } }
}

/** "음성": the dictation language and wait, reading answers aloud and alarm approval by voice. */
@Composable
internal fun VoicePage(settings: SettingsStore, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val voice by settings.voiceLanguage.collectAsState(SettingsStore.DEFAULT_VOICE_LANGUAGE)
    val voiceGender by settings.voiceGender.collectAsState(com.phoneuse.app.VoiceGender.FEMALE)
    val dictationWait by settings.dictationWaitSeconds.collectAsState(SettingsStore.DEFAULT_DICTATION_WAIT_SECONDS)
    val readAloud by settings.readAloud.collectAsState(false)
    val elevenLabsKey by settings.elevenLabsApiKey.collectAsState("")
    val elevenLabsVoiceId by settings.elevenLabsVoiceId.collectAsState(com.phoneuse.voice.ElevenLabsVoices.DEFAULT_VOICE_ID)
    val voiceLockEnabled by settings.voiceLockEnabled.collectAsState(false)
    val voiceLockThreshold by settings.voiceLockThreshold.collectAsState(com.phoneuse.voice.VoiceLock.DEFAULT_THRESHOLD)
    val voiceLockProfileRaw by settings.voiceLockProfile.collectAsState(null)
    val enrolledProfile = remember(voiceLockProfileRaw) { com.phoneuse.voice.VoiceLock.deserializeEmbedding(voiceLockProfileRaw) }

    var choice by remember { mutableStateOf<Choice?>(null) }
    var elevenKeyDialog by remember { mutableStateOf(false) }
    var elevenVoiceDialog by remember { mutableStateOf(false) }
    var enrolling by remember { mutableStateOf(false) }
    var verifying by remember { mutableStateOf(false) }
    var voiceLockStatus by remember { mutableStateOf<String?>(null) }

    val genderOptions = listOf(
        com.phoneuse.app.VoiceGender.FEMALE to tr("Female", "여성"),
        com.phoneuse.app.VoiceGender.MALE to tr("Male", "남성"),
        com.phoneuse.app.VoiceGender.SKY to tr("Sky (Aoede)", "Sky (Aoede)"),
    )
    SettingsPage(tr("Voice", "음성"), onBack, modifier) {
        Section(tr("Speaking to it", "말로 부탁하기"))
        Group {
            NavRow(PuIcons.Mic, tr("Speak by voice", "음성으로 말하기"), label(VOICE_LABELS, voice), onClick = { choice = Choice.VOICE }, first = true, anchor = "voice.language")
            NavRow(PuIcons.Clock, tr("Dictation wait time", "받아쓰기 대기 시간"), label(DICTATION_WAIT_LABELS, dictationWait), onClick = { choice = Choice.DICTATION_WAIT }, anchor = "voice.wait")
            val heyKairo by settings.heyKairoWakeEnabled.collectAsState(false)
            val speedNow by settings.controlSpeed.collectAsState(ControlSpeed.NORMAL)
            val slowMode = speedNow == ControlSpeed.SLOW
            SwitchRow(
                PuIcons.Spark,
                tr("Hey Kairo Voice Wake-Up", "Hey Kairo 음성 호출"),
                if (slowMode) {
                    tr("Auto-disabled in Slow (Low-end) mode to save RAM and battery.", "RAM·배터리 절약을 위해 천천히(저사양) 모드에서 자동 해제됩니다.")
                } else {
                    tr("Background listener for \"Hey Kairo\". Respects Voice Lock and opens the glowing assistant overlay.", "\"Hey Kairo\"를 감지해 글로우 어시스턴트 오버레이를 엽니다. 보이스 락을 준수합니다.")
                },
                checked = heyKairo && !slowMode,
                enabled = !slowMode,
                anchor = "voice.heyKairo",
            ) { v ->
                scope.launch {
                    settings.setHeyKairoWakeEnabled(v)
                    if (v) {
                        if (!Permissions.status(context, PermissionKey.MICROPHONE).granted) {
                            Permissions.open(context, PermissionKey.MICROPHONE)
                        } else {
                            com.phoneuse.assist.HeyKairoWakeService.start(context)
                        }
                    } else {
                        com.phoneuse.assist.HeyKairoWakeService.stop(context)
                    }
                }
            }
            NavRow(
                PuIcons.Phone,
                tr("Default digital assistant", "기본 디지털 어시스턴트"),
                if (Permissions.status(context, PermissionKey.ASSISTANT).granted) tr("Selected", "선택됨") else tr("Set default", "기본 설정"),
                sub = tr("Use KAIRO for the system ASSIST gesture and side button", "시스템 어시스턴트 제스처 및 측면 버튼에 KAIRO 사용"),
                onClick = { Permissions.open(context, PermissionKey.ASSISTANT) },
                anchor = "voice.assistant",
            )
            NavRow(
                PuIcons.Mic,
                tr("Preview glowing overlay", "글로우 오버레이 미리보기"),
                null,
                sub = tr("Opens the bottom glowing KAIRO Assistant sheet", "하단 글로우 KAIRO 어시스턴트 시트를 엽니다"),
                onClick = { com.phoneuse.assist.HeyKairoWakeService.launchGlowOverlay(context) },
            )
        }
        Section(tr("Assistant voice persona", "어시스턴트 목소리"))
        AnchoredSegment("voice.gender") {
            Segmented(genderOptions, voiceGender, { scope.launch { settings.setVoiceGender(it) } })
        }
        Note(tr("Sky pairs Aoede / Zephyr for a warm, airy conversational tone.", "Sky는 Aoede / Zephyr 조합으로 부드럽고 자연스러운 대화 톤을 제공해요."))
        Section(tr("ElevenLabs voice (optional)", "ElevenLabs 음성 (선택)"))
        Group {
            NavRow(
                PuIcons.Lock,
                tr("ElevenLabs API Key", "ElevenLabs API 키"),
                if (elevenLabsKey.isNotBlank()) tr("Saved", "저장됨") else tr("Not set", "미설정"),
                sub = tr("Optional custom cloud TTS voice synthesis", "선택 사항: 클라우드 음성 합성 API 키"),
                onClick = { elevenKeyDialog = true },
                first = true,
                anchor = "voice.elevenLabsKey",
            )
            NavRow(
                PuIcons.Spark,
                tr("ElevenLabs voice", "ElevenLabs 목소리"),
                com.phoneuse.voice.ElevenLabsVoices.labelFor(elevenLabsVoiceId),
                onClick = { elevenVoiceDialog = true },
                anchor = "voice.elevenLabsVoice",
            )
        }
        Section(tr("On-device Voice Lock", "기기 내 보이스 락"))
        Group {
            SwitchRow(
                PuIcons.Shield,
                tr("Require owner voice", "소유자 음성만 허용"),
                tr("Gates voice triggers using local cosine-similarity verification (threshold ${"%.2f".format(voiceLockThreshold)}).", "로컬 코사인 유사도 검증(임계값 ${"%.2f".format(voiceLockThreshold)})으로 소유자 음성만 허용해요."),
                checked = voiceLockEnabled,
                enabled = enrolledProfile != null || voiceLockEnabled,
                first = true,
                anchor = "voice.lock",
            ) { v -> scope.launch { settings.setVoiceLockEnabled(v) } }
            NavRow(
                PuIcons.Mic,
                if (enrolling) tr("Recording sample…", "음성 샘플 녹음 중…") else tr("Enroll owner voice", "소유자 음성 등록"),
                if (enrolledProfile != null) tr("Enrolled", "등록됨") else tr("Not enrolled", "미등록"),
                sub = voiceLockStatus ?: tr("Captures 3 short on-device samples. Never leaves your phone.", "기기 내에서 짧은 음성 샘플 3개를 저장해요. 외부로 전송되지 않아요."),
                onClick = {
                    if (enrolling || verifying) return@NavRow
                    if (!Permissions.status(context, PermissionKey.MICROPHONE).granted) {
                        Permissions.open(context, PermissionKey.MICROPHONE)
                        return@NavRow
                    }
                    scope.launch {
                        enrolling = true
                        val samples = mutableListOf<FloatArray>()
                        for (i in 1..3) {
                            voiceLockStatus = tr("Speak now ($i/3)…", "지금 말씀해 주세요 ($i/3)…")
                            val pcm = com.phoneuse.voice.VoiceLock.recordSample(2000L)
                            val emb = pcm?.let { com.phoneuse.voice.VoiceLock.extractEmbedding(it) }
                            if (emb != null) samples += emb
                        }
                        val profile = com.phoneuse.voice.VoiceLock.enroll(samples)
                        if (profile != null) {
                            settings.setVoiceLockProfile(com.phoneuse.voice.VoiceLock.serializeEmbedding(profile))
                            settings.setVoiceLockEnabled(true)
                            voiceLockStatus = tr("Voiceprint saved (${samples.size}/3 samples)", "보이스프린트 저장됨 (${samples.size}/3)")
                            Toast.makeText(context, tr("Owner voice enrolled", "소유자 음성 등록 완료"), Toast.LENGTH_SHORT).show()
                        } else {
                            voiceLockStatus = tr("Too quiet or noisy — please try again", "소리가 작거나 잡음이 많아요. 다시 시도해 주세요")
                        }
                        enrolling = false
                    }
                },
                anchor = "voice.lockEnroll",
            )
            if (enrolledProfile != null) {
                NavRow(
                    PuIcons.Check,
                    if (verifying) tr("Verifying…", "검증 중…") else tr("Test voice match", "음성 일치 테스트"),
                    null,
                    sub = tr("Checks cosine similarity against your enrolled voiceprint", "등록된 보이스프린트와 코사인 유사도를 비교해요"),
                    onClick = {
                        if (verifying || enrolling) return@NavRow
                        scope.launch {
                            verifying = true
                            voiceLockStatus = tr("Speak to verify…", "확인할 음성을 말씀해 주세요…")
                            val pcm = com.phoneuse.voice.VoiceLock.recordSample(2000L)
                            val candidate = pcm?.let { com.phoneuse.voice.VoiceLock.extractEmbedding(it) }
                            if (candidate != null) {
                                val score = com.phoneuse.voice.VoiceLock.cosineSimilarity(candidate, enrolledProfile)
                                val matched = score >= voiceLockThreshold
                                voiceLockStatus = if (matched) {
                                    tr("Matched (${"%.2f".format(score)} ≥ ${"%.2f".format(voiceLockThreshold)})", "일치함 (${"%.2f".format(score)})")
                                } else {
                                    tr("Rejected (${"%.2f".format(score)} < ${"%.2f".format(voiceLockThreshold)})", "불일치 (${"%.2f".format(score)})")
                                }
                            } else {
                                voiceLockStatus = tr("Could not capture clear speech", "음성을 명확히 인식하지 못했어요")
                            }
                            verifying = false
                        }
                    },
                )
                SettingRow(
                    PuIcons.Trash,
                    tr("Clear enrolled voiceprint", "등록된 음성 삭제"),
                    color = pu.danger,
                    onClick = {
                        scope.launch {
                            settings.setVoiceLockEnabled(false)
                            settings.setVoiceLockProfile(null)
                            voiceLockStatus = tr("Voiceprint cleared", "보이스프린트가 삭제되었어요")
                        }
                    },
                )
            }
        }
        Section(tr("It speaks", "읽어 주기"))
        Group {
            SwitchRow(PuIcons.Chat, tr("Read answers aloud", "답 소리 내어 읽기"), tr("Reads the answer when a task finishes (uses selected voice pitch & persona)", "작업이 끝나면 선택한 목소리 톤으로 답을 읽어 줘요"), readAloud, first = true, anchor = "voice.readAloud") { v -> scope.launch { settings.setReadAloud(v) } }
        }
    }
    when (choice) {
        Choice.VOICE -> ChoiceDialog(tr("Speak by voice", "음성으로 말하기"), VOICE_LABELS, voice, { choice = null }) { v -> scope.launch { settings.setVoiceLanguage(v) } }
        Choice.DICTATION_WAIT -> ChoiceDialog(
            tr("Dictation wait time", "받아쓰기 대기 시간"), DICTATION_WAIT_LABELS, dictationWait, { choice = null },
            note = tr("How long the mic waits for your first word. In the chat box and the floating panel it also waits this long through a pause.", "마이크가 첫마디를 기다리는 시간이에요. 채팅 입력창과 플로팅 패널에서는 말하다 멈췄을 때도 이만큼 기다려요."),
        ) { seconds -> scope.launch { settings.setDictationWaitSeconds(seconds) } }
        else -> Unit
    }
    if (elevenKeyDialog) {
        var keyDraft by rememberSaveable { mutableStateOf(elevenLabsKey) }
        PuDialog(
            title = tr("ElevenLabs API Key", "ElevenLabs API 키"),
            onDismiss = { elevenKeyDialog = false },
            confirm = tr("Save", "저장"),
            onConfirm = {
                elevenKeyDialog = false
                scope.launch { settings.setElevenLabsApiKey(keyDraft) }
            },
        ) {
            BodyText(tr("Stored encrypted on this device with Android Keystore. Leave blank to clear.", "Android Keystore로 암호화되어 기기에 저장돼요. 비우면 삭제됩니다."), Modifier.padding(bottom = 10.dp), pu.textSub)
            FieldBox(keyDraft, { keyDraft = it.trim() }, "xi-...", tr("ElevenLabs API Key", "ElevenLabs API 키"), fill = pu.sunken)
        }
    }
    if (elevenVoiceDialog) {
        val options = com.phoneuse.voice.ElevenLabsVoices.PRESETS.map { it.id to "${it.name} · ${it.description}" }
        ChoiceDialog(
            tr("ElevenLabs voice", "ElevenLabs 목소리"),
            options,
            elevenLabsVoiceId,
            { elevenVoiceDialog = false },
        ) { id -> scope.launch { settings.setElevenLabsVoiceId(id) } }
    }
}

/** "화면 표시": theme, accent glow preset, and text size, each chosen right on the page. */
@Composable
internal fun DisplayPage(settings: SettingsStore, theme: ThemeMode, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val fontSize by settings.fontSize.collectAsState(FontSize.DEFAULT)
    val accent by settings.accentPreset.collectAsState(AccentPreset.CYAN_INDIGO)
    SettingsPage(tr("Display", "화면 표시"), onBack, modifier) {
        Section(tr("Theme", "테마"))
        AnchoredSegment("display.theme") { Segmented(THEME_OPTIONS, theme, { scope.launch { settings.setThemeMode(it) } }) }
        Section(tr("Accent glow", "강조 글로우 색상"))
        AnchoredSegment("display.accent") {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(pu.surface)
                    .border(1.dp, pu.line, RoundedCornerShape(18.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AccentPreset.entries.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { preset ->
                            val selected = preset == accent
                            val labelText = when (preset) {
                                AccentPreset.CYAN_INDIGO -> tr("Cyan / Indigo", "시안 / 인디고")
                                AccentPreset.EMERALD_TEAL -> tr("Emerald / Teal", "에메랄드 / 틸")
                                AccentPreset.CRIMSON_AMBER -> tr("Crimson / Amber", "크림슨 / 앰버")
                                AccentPreset.VIOLET_MAGENTA -> tr("Violet / Magenta", "바이올렛 / 마젠타")
                            }
                            Row(
                                Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) pu.accentSoft else pu.bubble)
                                    .border(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) pu.accent else pu.line,
                                        shape = RoundedCornerShape(14.dp),
                                    )
                                    .clickable { scope.launch { settings.setAccentPreset(preset) } }
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(Brush.linearGradient(preset.glowGradient()))
                                        .border(1.dp, pu.bg.copy(alpha = 0.6f), CircleShape),
                                )
                                Text(
                                    labelText,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) pu.accentText else pu.text,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
        Section(tr("Text size", "글자 크기"))
        AnchoredSegment("display.font") { Segmented(FONT_LABELS, fontSize, { scope.launch { settings.setFontSize(it) } }) }
        val useSystemFont by settings.useSystemFont.collectAsState(false)
        val liquidGlass by settings.liquidGlassDock.collectAsState(true)
        Section(tr("Appearance effects", "화면 효과"))
        Group {
            SwitchRow(
                PuIcons.Lines,
                tr("Use System Font", "시스템 폰트 사용"),
                tr("Switches typography to your device's default system font family.", "기기의 기본 시스템 글꼴로 표시해요."),
                checked = useSystemFont,
                first = true,
                anchor = "display.systemFont",
            ) { v -> scope.launch { settings.setUseSystemFont(v) } }
            SwitchRow(
                PuIcons.Spark,
                tr("Liquid Glass dock", "리퀴드 글래스 독"),
                tr("Android 12+ blur and specular refraction on the floating bottom dock (auto-off in Slow mode).", "하단 플로팅 독에 Android 12+ 블러 및 굴절 효과를 적용해요 (천천히 모드에서는 자동 해제)."),
                checked = liquidGlass,
                anchor = "display.liquidGlass",
            ) { v -> scope.launch { settings.setLiquidGlassDock(v) } }
        }
    }
}

/** A control that is not a row, still found by search: it scrolls into view the same way. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AnchoredSegment(anchor: String, content: @Composable () -> Unit) {
    val requester = remember { BringIntoViewRequester() }
    val target = LocalSettingsTarget.current
    if (target == anchor) LaunchedEffect(anchor) {
        delay(120)
        requester.bringIntoView()
    }
    Box(Modifier.bringIntoViewRequester(requester)) { content() }
}

/** "고급": tools for looking into how a run went, and experimental features (off by default). */
@Composable
internal fun AdvancedPage(settings: SettingsStore, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var diagnosticControls by remember { mutableStateOf(com.phoneuse.chat.diagnosticsEnabled(context)) }
    val geminiLive by settings.geminiLive.collectAsState(false)
    SettingsPage(tr("Advanced", "고급"), onBack, modifier) {
        Group(Modifier.padding(top = 6.dp)) {
            SwitchRow(PuIcons.Gear, tr("Show diagnostic controls", "진단 도구 표시"),
                tr("Record masked tool details for new steps and preview one run before saving.", "새 단계의 도구 정보를 가려서 기록하고 한 작업씩 미리 보고 저장해요."), diagnosticControls, first = true, anchor = "advanced.diagnostics") {
                com.phoneuse.chat.setDiagnostics(context, it)
                diagnosticControls = it
            }
            NavRow(PuIcons.Gear, tr("App info in Android settings", "Android 앱 정보"), null, onClick = { Permissions.openAppDetails(context) },
                sub = tr("Storage, battery use, force stop", "저장공간, 배터리 사용량, 강제 종료"))
        }
        Section(tr("Experimental features", "실험 기능"))
        Group {
            SwitchRow(PuIcons.Mic, tr("Gemini Live (experimental)", "Gemini Live (실험)"),
                tr("Experimental: may change or stop working. Adds it to the chat's ⋯ menu.", "실험 기능이라 바뀌거나 잘 안 될 수 있어요. 대화 화면 ⋯ 메뉴에 나와요."),
                geminiLive, first = true, anchor = "advanced.geminiLive") { v -> scope.launch { settings.setGeminiLive(v) } }
        }
    }
}

/** "앱 정보": the version and the bundled libraries. */
@Composable
internal fun AboutPage(onOpenLicenses: () -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    SettingsPage(tr("About", "앱 정보"), onBack, modifier) {
        Column(
            Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            com.phoneuse.ui.theme.KairoLogo(size = 76.dp)
            Text("KAIRO", fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp, color = pu.text, textAlign = TextAlign.Center)
            Text(tr("Your warm, intelligent AI phone companion", "당신의 폰을 대신 써 주는 따뜻한 AI 동반자"), fontSize = 13.sp, color = pu.textSub, textAlign = TextAlign.Center)
        }
        Group {
            SettingRow(PuIcons.Info, tr("Version", "버전"), anchor = "about.version") { ValueText(BuildConfig.VERSION_NAME, mono = true, chevron = false) }
            NavRow(PuIcons.File, tr("Open-source licenses", "오픈소스 라이선스"), null, sub = tr("Libraries bundled in this app", "이 앱에 들어 있는 라이브러리"), onClick = onOpenLicenses, anchor = "about.licenses")
        }
    }
}

/** "개인정보와 데이터": how long chats are kept, exporting them, and deleting everything. */
@Composable
internal fun PrivacyPage(
    settings: SettingsStore,
    onOpenExport: () -> Unit,
    onOpenPermissions: () -> Unit,
    onDeleteAll: suspend () -> String,
    countExpired: suspend (Int) -> Int,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val retention by settings.retentionDays.collectAsState(0)
    var retentionDialog by remember { mutableStateOf(false) }
    var deleteAllDialog by remember { mutableStateOf(false) }
    // A shorter retention that would delete conversations at once: (days, how many) until confirmed.
    var shorten by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    SettingsPage(tr("Privacy and data", "개인정보와 데이터"), onBack, modifier) {
        Section(tr("What the AI sees", "AI가 보는 것"))
        Group {
            SettingRow(PuIcons.Screen, tr("The whole screen while it works", "작업 중에는 화면 전체"), sub = tr("Screenshots and the screen's text go to your AI provider only during a task you started", "직접 시작한 작업 중에만 스크린샷과 화면 글자를 AI 제공자에게 보내요"))
            NavRow(PuIcons.Shield, tr("Permissions and keys", "권한과 키"), null, onClick = onOpenPermissions, sub = tr("See and revoke what the app can do", "앱이 할 수 있는 것을 보고 해제해요"))
        }
        Note(tr("The model always sees the whole screen, screenshots included, so it can act reliably.", "정확하게 조작하도록 모델은 항상 화면 전체(스크린샷 포함)를 봐요."))
        Section(tr("Chats", "대화"))
        Group {
            NavRow(PuIcons.Clock, tr("Keep chat history", "대화 기록 보관"), label(RETENTION_LABELS, retention), onClick = { retentionDialog = true }, first = true, anchor = "privacy.retention")
            NavRow(PuIcons.File, tr("Export chats", "대화 내보내기"), tr("JSON · Markdown · Text", "JSON · Markdown · 텍스트"), onClick = onOpenExport)
        }
        Section(tr("Delete", "삭제"))
        Group {
            SettingRow(PuIcons.Trash, tr("Delete all chats and memory", "모든 대화와 기억 삭제"), color = pu.danger, anchor = "privacy.deleteAll", onClick = { deleteAllDialog = true })
        }
    }
    if (retentionDialog) ChoiceDialog(
        tr("Keep chat history", "대화 기록 보관"), RETENTION_LABELS, retention, { retentionDialog = false },
        note = tr("Chats older than this, counted from the last message, are cleared every day. Deleted chats can't be restored.", "마지막 대화 뒤로 이 기간이 지난 대화는 매일 정리돼요. 지운 대화는 되돌릴 수 없어요."),
    ) { v ->
        scope.launch {
            val shorter = v > 0 && (retention <= 0 || v < retention)
            val count = if (shorter) countExpired(v) else 0
            if (count > 0) shorten = v to count else settings.setRetentionDays(v)
        }
    }
    shorten?.let { (days, count) ->
        PuDialog(
            tr("Delete $count chats?", "대화 ${count}개를 지울까요?"),
            { shorten = null },
            tr("Delete and change", "지우고 바꾸기"),
            {
                shorten = null
                scope.launch { settings.setRetentionDays(days) }
            },
            danger = true,
        ) {
            BodyText(tr("Shortening the retention to ‘${label(RETENTION_LABELS, days)}’ deletes $count older chats right away. This can't be undone.", "보관 기간을 ‘${label(RETENTION_LABELS, days)}’로 줄이면 그보다 오래된 대화 ${count}개가 바로 지워져요. 되돌릴 수 없어요."))
        }
    }
    if (deleteAllDialog) {
        DeleteDialog(
            title = tr("Delete all chats and memory?", "모든 대화와 기억을 지울까요?"),
            body = tr("Saved chats and messages, memories, app tips, 'About me', notification history, routines and usage will all be deleted. ", "저장된 대화와 메시지, 기억, 앱 조작 요령, '나에 대해', 알림 기록, 루틴과 사용량이 전부 지워져요. ") +
                tr("This can't be undone. Sign-ins and keys stay (you can remove them under Permissions).", "되돌릴 수 없어요. 로그인과 키는 남아요(권한 화면에서 해제할 수 있어요)."),
            confirm = tr("Delete all", "모두 삭제"),
            onConfirm = {
                deleteAllDialog = false
                scope.launch {
                    val line = onDeleteAll()
                    Toast.makeText(context, line, Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { deleteAllDialog = false },
        )
    }
}

@Composable
internal fun StyleDialog(initial: Personalization, onSave: (Personalization) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial.callName) }
    var polite by rememberSaveable { mutableStateOf(initial.polite) }
    var length by rememberSaveable { mutableStateOf(initial.length) }
    PuDialog(tr("Tone and name", "말투와 호칭"), onDismiss, tr("Save", "저장"), {
        onSave(initial.copy(callName = name.trim(), polite = polite, length = length))
        onDismiss()
    }) {
        FieldLabel(tr("Name to call you", "부를 이름"))
        FieldBox(name, { name = it.take(30) }, tr("e.g. Alex", "예: 지민님"), tr("Name to call you", "부를 이름"), fill = pu.sunken)
        FieldLabel(tr("Tone", "말투"))
        Segmented(listOf(true to tr("Formal", "존댓말"), false to tr("Casual", "반말")), polite, { polite = it })
        FieldLabel(tr("Answer length", "답 길이"))
        Segmented(AnswerLength.entries.map { it to it.label }, length, { length = it })
    }
}

@Composable
internal fun AboutDialog(initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    val c = pu
    var text by rememberSaveable { mutableStateOf(initial) }
    PuDialog(tr("Tell me about you", "나에 대해 알려주기"), onDismiss, tr("Save", "저장"), {
        onSave(text.trim())
        onDismiss()
    }) {
        BodyText(tr("Always used when answering. Write only what you want me to know, like your job, where you live or your interests.", "답할 때 늘 참고해요. 직업, 사는 곳, 관심사처럼 알려주고 싶은 것만 써 주세요."), Modifier.padding(bottom = 12.dp), c.textSub)
        FieldBox(
            text,
            { text = it.take(Personalization.ABOUT_MAX) },
            tr("e.g. I work as a developer in Seattle. I hike on weekends.", "예: 판교에서 개발자로 일해요. 주말엔 등산을 다녀요."),
            tr("About you", "나에 대해"),
            singleLine = false, minHeight = 130.dp, fill = c.sunken,
        )
        Text(
            "${text.length} / ${Personalization.ABOUT_MAX}",
            Modifier.fillMaxWidth().padding(top = 8.dp, end = 4.dp),
            style = MonoStyle, fontSize = 12.5.sp, color = c.textSub, textAlign = TextAlign.End,
        )
    }
}
