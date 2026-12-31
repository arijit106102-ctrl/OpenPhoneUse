package com.phoneuse.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoneuse.agent.ArtemisPhase
import com.phoneuse.agent.ArtemisReplay
import com.phoneuse.i18n.tr
import com.phoneuse.ui.theme.pu

/** Compact Execution Replay summary card for Google ARTEMIS-style Planner -> Operator -> Checker runs. */
@Composable
fun ArtemisReplayCard(
    replay: ArtemisReplay,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = pu
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(c.surface)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                tr("Execution Replay · ARTEMIS", "실행 리플레이 · ARTEMIS"),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = c.accentText,
                modifier = Modifier.weight(1f),
            )
            Text(
                tr("Close", "닫기"),
                fontSize = 11.5.sp,
                color = c.textSub,
                modifier = Modifier.clickable(role = Role.Button, onClick = onDismiss),
            )
        }
        Text(replay.summary, fontSize = 12.5.sp, color = c.text2)
        replay.steps.take(6).forEach { step ->
            val phaseLabel = when (step.phase) {
                ArtemisPhase.PLANNER -> "PLAN"
                ArtemisPhase.OPERATOR -> "ACT"
                ArtemisPhase.CHECKER -> "CHECK"
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.sunken)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (step.verified) c.accentSoft else c.dangerSoft)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        phaseLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (step.verified) c.accentText else c.danger,
                    )
                }
                Text(
                    step.action,
                    fontSize = 12.sp,
                    color = c.text,
                    modifier = Modifier.weight(1f),
                )
                Text(step.layer.label, fontSize = 10.sp, color = c.textSub)
            }
        }
    }
}
