package com.phoneuse.ui.settings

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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoneuse.app.CustomSkill
import com.phoneuse.app.SkillStore
import com.phoneuse.i18n.tr
import com.phoneuse.ui.theme.PuDialog
import com.phoneuse.ui.theme.PuIcons
import com.phoneuse.ui.theme.pu

/**
 * Dedicated manager screen for reusable custom Skills (prompt templates / workflows) and MCP server links.
 */
@Composable
internal fun SkillsAndMcpPage(
    onOpenConnectors: () -> Unit,
    connectorsSummary: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val store = remember(context) { SkillStore(context) }
    val skills by store.skills.collectAsState()
    var editing by remember { mutableStateOf<CustomSkill?>(null) }
    var adding by remember { mutableStateOf(false) }
    val c = pu

    SettingsPage(tr("MCP & custom skills", "MCP 및 커스텀 스킬"), onBack, modifier) {
        Section(tr("MCP servers", "MCP 서버"))
        Group {
            NavRow(
                PuIcons.Globe,
                tr("Manage MCP servers", "MCP 서버 관리"),
                connectorsSummary.ifBlank { tr("HTTPS & localhost", "HTTPS · 로컬호스트") },
                sub = tr("Connect remote HTTPS or local 127.0.0.1 MCP tools with strict write/command gating.", "원격 HTTPS 및 로컬 127.0.0.1 MCP 도구를 안전하게 관리해요."),
                onClick = onOpenConnectors,
                first = true,
                anchor = "skills.mcp",
            )
        }

        Section(tr("Custom skills", "커스텀 스킬"))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.primary)
                    .clickable { adding = true }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(tr("+ New skill", "+ 새 스킬"), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = c.onPrimary)
            }
        }

        if (skills.isEmpty()) {
            Note(tr("No custom skills yet. Create reusable system prompt templates or workflows here.", "아직 등록된 커스텀 스킬이 없어요. 재사용할 프롬프트나 워크플로를 추가해 보세요."))
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (skill in skills) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(c.surface)
                            .border(1.dp, c.line, RoundedCornerShape(16.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(skill.name, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                                if (skill.description.isNotBlank()) {
                                    Text(skill.description, fontSize = 12.sp, color = c.textSub)
                                }
                            }
                            Switch(
                                checked = skill.enabled,
                                onCheckedChange = { store.toggle(skill.id, it) },
                            )
                        }
                        Text(
                            skill.promptTemplate,
                            fontSize = 12.sp,
                            color = c.text2,
                            maxLines = 3,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.bubble)
                                    .clickable { editing = skill }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text(tr("Edit", "편집"), fontSize = 12.sp, color = c.text)
                            }
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.dangerSoft)
                                    .clickable { store.delete(skill.id) }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text(tr("Delete", "삭제"), fontSize = 12.sp, color = c.danger)
                            }
                        }
                    }
                }
            }
        }
    }

    if (adding) {
        SkillEditorDialog(
            title = tr("New custom skill", "새 커스텀 스킬"),
            initialName = "",
            initialDesc = "",
            initialTemplate = "",
            onSave = { n, d, p ->
                store.add(n, d, p)
                adding = false
            },
            onDismiss = { adding = false },
        )
    }

    editing?.let { skill ->
        SkillEditorDialog(
            title = tr("Edit skill", "스킬 편집"),
            initialName = skill.name,
            initialDesc = skill.description,
            initialTemplate = skill.promptTemplate,
            onSave = { n, d, p ->
                store.update(skill.id, n, d, p)
                editing = null
            },
            onDismiss = { editing = null },
        )
    }
}

@Composable
private fun SkillEditorDialog(
    title: String,
    initialName: String,
    initialDesc: String,
    initialTemplate: String,
    onSave: (String, String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var desc by remember { mutableStateOf(initialDesc) }
    var template by remember { mutableStateOf(initialTemplate) }
    PuDialog(
        title = title,
        onDismiss = onDismiss,
        confirm = tr("Save", "저장"),
        onConfirm = {
            if (name.isNotBlank() && template.isNotBlank()) onSave(name, desc, template)
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text(tr("Skill name", "스킬 이름")) },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = desc,
                onValueChange = { desc = it },
                singleLine = true,
                label = { Text(tr("Short description (optional)", "설명 (선택)")) },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = template,
                onValueChange = { template = it },
                minLines = 3,
                maxLines = 6,
                label = { Text(tr("Prompt / workflow template", "프롬프트 / 워크플로 템플릿")) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
