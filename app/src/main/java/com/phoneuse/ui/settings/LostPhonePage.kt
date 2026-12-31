package com.phoneuse.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.phoneuse.app.SettingsStore
import com.phoneuse.i18n.tr
import com.phoneuse.security.LostPhoneGuard
import com.phoneuse.ui.theme.PuIcons
import com.phoneuse.ui.theme.PuSans
import com.phoneuse.ui.theme.pu
import kotlinx.coroutines.launch

/** Settings page for DeviceAdminReceiver activation and Lost-Phone Guard SMS trigger. */
@Composable
internal fun LostPhonePage(
    settings: SettingsStore,
    resumeTick: Int,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = pu

    val enabled by settings.lostPhoneEnabled.collectAsState(false)
    val savedCode by settings.lostPhoneSecretCode.collectAsState("")
    val savedOwner by settings.lostPhoneOwnerContact.collectAsState("")

    var codeDraft by remember(savedCode) { mutableStateOf(savedCode) }
    var ownerDraft by remember(savedOwner) { mutableStateOf(savedOwner) }
    var revealCode by remember { mutableStateOf(false) }

    val adminActive = remember(resumeTick) { LostPhoneGuard.isAdminActive(context) }
    var smsGranted by remember(resumeTick) {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED,
        )
    }

    val smsPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { map ->
        smsGranted = map[Manifest.permission.RECEIVE_SMS] == true && map[Manifest.permission.SEND_SMS] == true
    }

    SettingsPage(tr("Lost-Phone Guard", "분실 방지 보호"), onBack, modifier) {
        Section(tr("Protection", "보호"))
        Group {
            SwitchRow(
                PuIcons.Shield,
                tr("Enable Lost-Phone Guard", "분실 방지 보호 사용"),
                tr("When a matching secret SMS arrives, locks the screen, rings an alarm, and replies with GPS, battery, and owner info.", "설정한 비밀 SMS 코드가 도착하면 화면을 잠그고 알람을 울리며 GPS·배터리·연락처로 답장해요."),
                enabled,
                first = true,
                anchor = "lostphone.enabled",
            ) { v -> scope.launch { settings.setLostPhoneEnabled(v) } }
            NavRow(
                PuIcons.Lock,
                tr("Device Admin", "기기 관리자"),
                if (adminActive) tr("Active", "활성") else tr("Tap to enable", "탭하여 활성화"),
                dot = if (adminActive) c.success else c.accentText,
                sub = tr("Required to lock the screen remotely", "원격 화면 잠금에 필요해요"),
                onClick = {
                    runCatching { context.startActivity(LostPhoneGuard.activateAdminIntent(context)) }
                },
                anchor = "lostphone.admin",
            )
            NavRow(
                PuIcons.Chat,
                tr("SMS trigger permission", "SMS 트리거 권한"),
                if (smsGranted) tr("Allowed", "허용됨") else tr("Allow", "허용하기"),
                dot = if (smsGranted) c.success else c.accentText,
                sub = tr("Receive secret code and reply with location", "비밀 코드 수신 및 위치 답장"),
                onClick = {
                    smsPermLauncher.launch(arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.SEND_SMS))
                },
                anchor = "lostphone.sms",
            )
        }

        Section(tr("Secret trigger & owner info", "비밀 코드 및 소유자 정보"))
        Group {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("Secret SMS code (min 4 characters)", "비밀 SMS 코드 (4자 이상)"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.sunken).padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicTextField(
                        value = codeDraft,
                        onValueChange = { codeDraft = it },
                        singleLine = true,
                        visualTransformation = if (revealCode) VisualTransformation.None else PasswordVisualTransformation(),
                        textStyle = TextStyle(fontFamily = PuSans, fontSize = 14.5.sp, color = c.text),
                        cursorBrush = SolidColor(c.accent),
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        if (revealCode) tr("Hide", "숨기기") else tr("Show", "보기"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = c.accentText,
                        modifier = Modifier.clickable(role = Role.Button) { revealCode = !revealCode }.padding(start = 8.dp),
                    )
                }

                Text(tr("Owner contact info (returned in reply)", "소유자 연락처 (답장에 포함)"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.sunken).padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    if (ownerDraft.isEmpty()) {
                        Text(tr("e.g. Call +1-555-0100 if found", "예: 발견 시 010-1234-5678로 연락"), fontSize = 13.5.sp, color = c.textSub)
                    }
                    BasicTextField(
                        value = ownerDraft,
                        onValueChange = { ownerDraft = it },
                        singleLine = true,
                        textStyle = TextStyle(fontFamily = PuSans, fontSize = 14.5.sp, color = c.text),
                        cursorBrush = SolidColor(c.accent),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Spacer(Modifier.height(2.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.primary)
                        .clickable(role = Role.Button) {
                            scope.launch {
                                val trimmed = codeDraft.trim()
                                if (trimmed.isNotEmpty() && trimmed.length < 4) {
                                    Toast.makeText(context, tr("Use at least 4 characters for the secret code", "비밀 코드는 4자 이상 입력해 주세요"), Toast.LENGTH_SHORT).show()
                                    return@launch
                                }
                                settings.setLostPhoneSecretCode(trimmed)
                                settings.setLostPhoneOwnerContact(ownerDraft.trim())
                                Toast.makeText(context, tr("Lost-Phone Guard settings saved", "분실 방지 설정을 저장했어요"), Toast.LENGTH_SHORT).show()
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                ) {
                    Text(tr("Save settings", "설정 저장"), fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = c.onPrimary)
                }
            }
        }

        Section(tr("Quick test", "빠른 테스트"))
        Group {
            Row(
                Modifier.fillMaxWidth().padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ActionChip(tr("Test alarm", "알람 테스트")) {
                    LostPhoneGuard.ringAlarm(context, autoStopMs = 8_000L)
                }
                ActionChip(tr("Stop alarm", "알람 중지")) {
                    LostPhoneGuard.stopAlarm()
                }
                ActionChip(tr("Lock now", "지금 잠금")) {
                    val ok = LostPhoneGuard.lockScreen(context)
                    if (!ok) {
                        Toast.makeText(context, tr("Enable Device Admin first", "먼저 기기 관리자를 활성화해 주세요"), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        Section(tr("Reply preview", "답장 미리보기"))
        Group {
            val preview = remember(savedOwner, resumeTick) { LostPhoneGuard.buildReplyText(context, ownerDraft) }
            Text(preview, fontSize = 12.5.sp, lineHeight = 18.sp, color = c.text2, modifier = Modifier.padding(14.dp))
        }
    }
}

@Composable
private fun ActionChip(label: String, onClick: () -> Unit) {
    val c = pu
    Box(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(c.accentSoft)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(label, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = c.accentText)
    }
}
