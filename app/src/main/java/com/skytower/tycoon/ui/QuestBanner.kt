package com.skytower.tycoon.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AssignmentTurnedIn
import androidx.compose.material.icons.rounded.Engineering
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skytower.tycoon.QuestUiState

/** Compact card directly beneath TopHudBar displaying current quest progress and instant CLAIM button. */
@Composable
fun QuestBanner(
    questState: QuestUiState?,
    onOpenDetails: () -> Unit,
    onClaim: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (questState == null) return
    val q = questState.quest
    val fraction = (questState.progress.toFloat() / q.targetValue.coerceAtLeast(1)).coerceIn(0f, 1f)
    val borderColor = if (questState.completed) TowerColors.Green else TowerColors.NavyBorder

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(TowerColors.NavyCard.copy(alpha = 0.92f))
            .border(1.5.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable { if (questState.completed) onClaim() else onOpenDetails() }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Foreman avatar badge
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(if (questState.completed) TowerColors.GreenDark else TowerColors.NavyPanel)
                .border(1.5.dp, TowerColors.Gold, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (questState.completed) Icons.Rounded.AssignmentTurnedIn else Icons.Rounded.Engineering,
                contentDescription = "Foreman",
                tint = TowerColors.Gold,
                modifier = Modifier.size(20.dp),
            )
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Q${questState.index + 1}/${questState.total}: ${q.title}",
                    color = TowerColors.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "${questState.progress}/${q.targetValue}",
                    color = if (questState.completed) TowerColors.Green else TowerColors.Gold,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
            // Progress bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(TowerColors.NavyDeep),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(if (questState.completed) TowerColors.Green else TowerColors.Gold),
                )
            }
        }

        if (questState.completed) {
            Button(
                onClick = onClaim,
                colors = ButtonDefaults.buttonColors(
                    containerColor = TowerColors.Green,
                    contentColor = TowerColors.NavyDeep,
                ),
                shape = RoundedCornerShape(10.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.height(32.dp),
            ) {
                Text("CLAIM", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
            }
        } else {
            Column(horizontalAlignment = Alignment.End) {
                Text("+${q.rewardCoins}c", color = TowerColors.Gold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text("+${q.rewardGems}g", color = TowerColors.GemCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
