package com.skytower.tycoon.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skytower.tycoon.GameUiState

/**
 * 2-row Dark Navy Top HUD:
 *  Row 1: Level Star (+ XP progress), Population, Coins (compact 4.17K / 1.2M), Gems.
 *  Row 2: Builders (busy/max), Power net/usage (red when deficit), Water net/usage (red when deficit).
 */
@Composable
fun TopHudBar(
    state: GameUiState,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(TowerColors.NavyDeep.copy(alpha = 0.94f))
            .statusBarsPadding()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Row 1: Level Star, Population, Coins, Gems
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            LevelStarBadge(
                level = state.level,
                xpFraction = if (state.xpForNext > 0) (state.xp.toFloat() / state.xpForNext).coerceIn(0f, 1f) else 0f,
            )
            HudPill(
                icon = Icons.Rounded.Groups,
                iconTint = Color(0xFF93C5FD),
                text = state.population.toString(),
                modifier = Modifier.weight(0.85f),
            )
            HudPill(
                icon = Icons.Rounded.MonetizationOn,
                iconTint = TowerColors.Gold,
                text = formatCompactNumber(state.coins),
                subText = "+${formatCompactNumber(state.incomePerMin)}/m",
                modifier = Modifier.weight(1.35f),
            )
            HudPill(
                icon = Icons.Rounded.Diamond,
                iconTint = TowerColors.GemCyan,
                text = state.gems.toString(),
                modifier = Modifier.weight(0.85f),
            )
        }

        // Row 2: Builders (busy/max), Power (red if negative), Water (red if negative)
        val powerNet = state.totalPower - state.usedPower
        val waterNet = state.totalWater - state.usedWater
        val powerDeficit = powerNet < 0
        val waterDeficit = waterNet < 0
        val freeBuilders = (state.maxBuilders - state.busyBuilders).coerceAtLeast(0)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            HudPill(
                icon = Icons.Rounded.Construction,
                iconTint = if (freeBuilders == 0) TowerColors.Gold else TowerColors.Green,
                text = "${state.busyBuilders}/${state.maxBuilders}",
                label = "BUILDERS",
                isAlert = false,
                modifier = Modifier.weight(1f),
            )
            HudPill(
                icon = Icons.Rounded.Bolt,
                iconTint = if (powerDeficit) TowerColors.RedAlert else TowerColors.Gold,
                text = "${if (powerNet >= 0) "+" else ""}$powerNet",
                subText = "${state.usedPower}/${state.totalPower}",
                isAlert = powerDeficit,
                modifier = Modifier.weight(1f),
            )
            HudPill(
                icon = Icons.Rounded.WaterDrop,
                iconTint = if (waterDeficit) TowerColors.RedAlert else Color(0xFF38BDF8),
                text = "${if (waterNet >= 0) "+" else ""}$waterNet",
                subText = "${state.usedWater}/${state.totalWater}",
                isAlert = waterDeficit,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun LevelStarBadge(level: Int, xpFraction: Float) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(TowerColors.NavyPanel)
            .border(1.5.dp, TowerColors.Gold.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.Star,
                contentDescription = "Level",
                tint = TowerColors.Gold,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(2.dp))
            Text(
                text = "$level",
                color = TowerColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
            )
        }
        Spacer(Modifier.height(2.dp))
        Box(
            modifier = Modifier
                .width(34.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(TowerColors.NavyDeep),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(xpFraction)
                    .height(4.dp)
                    .background(TowerColors.Gold),
            )
        }
    }
}

@Composable
private fun HudPill(
    icon: ImageVector,
    iconTint: Color,
    text: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    subText: String? = null,
    isAlert: Boolean = false,
) {
    val bg = if (isAlert) Color(0xFF471825) else TowerColors.NavyPanel
    val border = if (isAlert) TowerColors.RedAlert else TowerColors.NavyBorder
    val textColor = if (isAlert) Color(0xFFFFB3B6) else TowerColors.TextPrimary

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(1.2.dp, border, RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(17.dp),
        )
        Column(verticalArrangement = Arrangement.Center) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = text,
                    color = textColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                if (label != null) {
                    Text(
                        text = label,
                        color = TowerColors.TextMuted,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
            if (subText != null) {
                Text(
                    text = subText,
                    color = if (isAlert) TowerColors.RedAlert else TowerColors.TextMuted,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}
