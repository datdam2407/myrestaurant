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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skytower.tycoon.RoomUiItem
import com.skytower.tycoon.simulation.RoomStatus

/**
 * Bottom sheet shown when tapping an existing room:
 * Displays Level, operational status, income/min, Level Up button, Speed Up (gems) while building/upgrading, and Demolish.
 */
@Composable
fun RoomInspectorSheet(
    room: RoomUiItem,
    coins: Double,
    gems: Int,
    hasFreeBuilder: Boolean,
    onLevelUp: () -> Unit,
    onSpeedUp: () -> Unit,
    onDemolish: () -> Unit,
    onDismiss: () -> Unit,
) {
    Surface(
        color = TowerColors.NavyCard,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.5.dp, TowerColors.NavyBorder, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(room.type.name, color = TowerColors.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                        StatusBadge(room.status, room.isUpgrading)
                    }
                    Text(
                        "${room.floorLabel} · Slot ${room.slotIndex + 1} · Level ${room.level}/${room.type.maxLevel}",
                        color = TowerColors.TextMuted,
                        fontSize = 12.sp,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TowerColors.TextMuted)
                }
            }

            // Stats row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatChip(
                    title = "INCOME",
                    value = if (room.incomePerMin > 0) "${formatCompactNumber(room.incomePerMin)}/m" else "Utility",
                    accent = TowerColors.Gold,
                    modifier = Modifier.weight(1f),
                )
                StatChip(
                    title = "POWER",
                    value = "${if (room.type.powerDelta > 0) "+" else ""}${room.type.powerDelta}⚡",
                    accent = if (room.status == RoomStatus.NO_POWER) TowerColors.RedAlert else TowerColors.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                StatChip(
                    title = "WATER",
                    value = "${if (room.type.waterDelta > 0) "+" else ""}${room.type.waterDelta}💧",
                    accent = if (room.status == RoomStatus.NO_WATER) TowerColors.RedAlert else TowerColors.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
            }

            // Construction / Upgrade progress bar + Speed Up button
            if (room.isBusy) {
                val frac = (1.0 - room.remainingSec / room.totalSec.coerceAtLeast(0.01)).toFloat().coerceIn(0f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            if (room.isUpgrading) "Upgrading to Lv.${room.level + 1}..." else "Under Construction...",
                            color = TowerColors.Gold,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            formatDuration(room.remainingSec),
                            color = TowerColors.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape)
                            .background(TowerColors.NavyDeep),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(frac)
                                .height(8.dp)
                                .background(TowerColors.Green),
                        )
                    }
                }
            }

            // Action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (room.isBusy) {
                    Button(
                        onClick = onSpeedUp,
                        enabled = gems >= room.speedUpGems,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TowerColors.GemCyan,
                            contentColor = TowerColors.NavyDeep,
                            disabledContainerColor = TowerColors.LockedGray,
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1.4f),
                    ) {
                        Icon(Icons.Rounded.FlashOn, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("SPEED UP (${room.speedUpGems}", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                        Icon(Icons.Rounded.Diamond, contentDescription = null, modifier = Modifier.size(13.dp))
                        Text(")", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                    }
                } else if (room.canUpgrade) {
                    val canAfford = coins >= room.upgradeCost && hasFreeBuilder
                    Button(
                        onClick = onLevelUp,
                        enabled = canAfford,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TowerColors.Green,
                            contentColor = TowerColors.NavyDeep,
                            disabledContainerColor = TowerColors.LockedGray,
                            disabledContentColor = TowerColors.TextMuted,
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1.4f),
                    ) {
                        Icon(Icons.Rounded.ArrowUpward, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                "LEVEL UP · $${formatCompactNumber(room.upgradeCost)}",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.sp,
                            )
                            if (room.nextIncomePerMin > room.incomePerMin) {
                                Text(
                                    "→ ${formatCompactNumber(room.nextIncomePerMin)}/m",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .weight(1.4f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(TowerColors.NavyPanel)
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("MAX LEVEL", color = TowerColors.Gold, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                    }
                }

                OutlinedButton(
                    onClick = onDemolish,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(0.75f),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TowerColors.RedAlert),
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Demolish", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("+$${formatCompactNumber(room.demolishRefund)}", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun StatChip(title: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(TowerColors.NavyPanel)
            .border(1.dp, TowerColors.NavyBorder, RoundedCornerShape(10.dp))
            .padding(vertical = 8.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, color = TowerColors.TextMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        Text(value, color = accent, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
fun StatusBadge(status: RoomStatus, isUpgrading: Boolean) {
    val (label, bg) = when {
        status == RoomStatus.UNDER_CONSTRUCTION -> "BUILDING" to TowerColors.GoldDark
        isUpgrading -> "UPGRADING" to TowerColors.GoldDark
        status == RoomStatus.NO_POWER -> "NO POWER" to TowerColors.RedAlert
        status == RoomStatus.NO_WATER -> "NO WATER" to TowerColors.RedAlert
        else -> "ACTIVE" to TowerColors.GreenDark
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(label, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
    }
}
