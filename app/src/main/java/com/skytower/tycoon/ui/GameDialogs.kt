package com.skytower.tycoon.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.skytower.tycoon.OfflineEarningsDialogState
import com.skytower.tycoon.QuestUiState

@Composable
fun QuestDetailDialog(
    questState: QuestUiState,
    onClaim: () -> Unit,
    onDismiss: () -> Unit,
) {
    val q = questState.quest
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = TowerColors.NavyCard,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, TowerColors.Gold, RoundedCornerShape(18.dp)),
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "FOREMAN BRIEFING (${questState.index + 1}/${questState.total})",
                    color = TowerColors.Gold,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Text(q.title, color = TowerColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    "\"${q.foremanDialogue}\"",
                    color = TowerColors.TextMuted,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(TowerColors.NavyPanel, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    Text("+${q.rewardCoins} Coins", color = TowerColors.Gold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text("+${q.rewardGems} Gems", color = TowerColors.GemCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text("+${q.rewardXp} XP", color = TowerColors.Green, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = { if (questState.completed) onClaim() else onDismiss() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (questState.completed) TowerColors.Green else TowerColors.Gold,
                        contentColor = TowerColors.NavyDeep,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        if (questState.completed) "CLAIM REWARDS" else "GOT IT (${questState.progress}/${q.targetValue})",
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }
        }
    }
}

@Composable
fun OfflineEarningsDialog(
    data: OfflineEarningsDialogState,
    onCollect: () -> Unit,
) {
    Dialog(onDismissRequest = onCollect) {
        Surface(
            color = TowerColors.NavyCard,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, TowerColors.Gold, RoundedCornerShape(18.dp)),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("WELCOME BACK!", color = TowerColors.Gold, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    "While you were away for ${formatDuration(data.elapsedSeconds.toDouble())}, your tower earned:",
                    color = TowerColors.TextMuted,
                    fontSize = 13.sp,
                )
                Text(
                    "+$${formatCompactNumber(data.earnedCoins)}",
                    color = TowerColors.Green,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Black,
                )
                Button(
                    onClick = onCollect,
                    colors = ButtonDefaults.buttonColors(containerColor = TowerColors.Green, contentColor = TowerColors.NavyDeep),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("COLLECT", fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}
