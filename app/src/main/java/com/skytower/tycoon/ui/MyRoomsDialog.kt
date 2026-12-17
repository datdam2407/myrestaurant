package com.skytower.tycoon.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.skytower.tycoon.GameUiState
import com.skytower.tycoon.RoomUiItem
import com.skytower.tycoon.simulation.RoomCategory

private enum class MyRoomsFilter(val label: String) {
    ALL("ALL"),
    ALERTS("ALERTS"),
    HOME("HOME"),
    OFFICE("OFFICE"),
    SUPPLY("SUPPLY"),
}

/**
 * Popup manager listing all constructed rooms with filter tabs (ALL, ALERTS, HOME, OFFICE, SUPPLY)
 * and one-tap FIX (for NO_POWER/NO_WATER) or Level Up actions.
 */
@Composable
fun MyRoomsDialog(
    state: GameUiState,
    onFixRoom: (RoomUiItem) -> Unit,
    onUpgradeRoom: (Long) -> Unit,
    onSpeedUpRoom: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var filter by remember {
        mutableStateOf(if (state.alertCount > 0) MyRoomsFilter.ALERTS else MyRoomsFilter.ALL)
    }

    val filtered = state.rooms.filter { r ->
        when (filter) {
            MyRoomsFilter.ALL -> true
            MyRoomsFilter.ALERTS -> r.hasAlert
            MyRoomsFilter.HOME -> r.type.category == RoomCategory.HOME
            MyRoomsFilter.OFFICE -> r.type.category == RoomCategory.OFFICE
            MyRoomsFilter.SUPPLY -> r.type.category == RoomCategory.SUPPLY || r.type.category == RoomCategory.INFRA
        }
    }
    val hasFreeBuilder = state.busyBuilders < state.maxBuilders

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = TowerColors.NavyCard,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .border(1.5.dp, TowerColors.NavyBorder, RoundedCornerShape(20.dp)),
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            "MY ROOMS (${state.rooms.size})",
                            color = TowerColors.TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Text(
                            if (state.alertCount > 0) "${state.alertCount} room(s) need power or water!" else "All systems operational",
                            color = if (state.alertCount > 0) TowerColors.RedAlert else TowerColors.Green,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TowerColors.TextMuted)
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Filter Tabs: ALL, ALERTS, HOME, OFFICE, SUPPLY
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    MyRoomsFilter.entries.forEach { tab ->
                        val active = tab == filter
                        val isAlertTab = tab == MyRoomsFilter.ALERTS && state.alertCount > 0
                        val bg = when {
                            active && isAlertTab -> TowerColors.RedAlert
                            active -> TowerColors.Gold
                            else -> TowerColors.NavyPanel
                        }
                        val fg = when {
                            active && isAlertTab -> Color.White
                            active -> TowerColors.NavyDeep
                            isAlertTab -> TowerColors.RedAlert
                            else -> TowerColors.TextMuted
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(bg)
                                .clickable { filter = tab }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            val title = if (tab == MyRoomsFilter.ALERTS && state.alertCount > 0) "ALERTS(${state.alertCount})" else tab.label
                            Text(title, color = fg, fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (filter == MyRoomsFilter.ALERTS) "No power or water issues!" else "No rooms built in this category yet.",
                            color = TowerColors.TextMuted,
                            fontSize = 13.sp,
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.height(340.dp),
                    ) {
                        items(filtered, key = { it.id }) { room ->
                            MyRoomRow(
                                room = room,
                                coins = state.coins,
                                gems = state.gems,
                                hasFreeBuilder = hasFreeBuilder,
                                onFix = { onFixRoom(room) },
                                onUpgrade = { onUpgradeRoom(room.id) },
                                onSpeedUp = { onSpeedUpRoom(room.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MyRoomRow(
    room: RoomUiItem,
    coins: Double,
    gems: Int,
    hasFreeBuilder: Boolean,
    onFix: () -> Unit,
    onUpgrade: () -> Unit,
    onSpeedUp: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(TowerColors.NavyPanel)
            .border(
                1.2.dp,
                if (room.hasAlert) TowerColors.RedAlert else TowerColors.NavyBorder,
                RoundedCornerShape(12.dp),
            )
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "${room.type.name} Lv.${room.level}",
                    color = TowerColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
                StatusBadge(room.status, room.isUpgrading)
            }
            Text(
                "${room.floorLabel} · Slot ${room.slotIndex + 1}" +
                    if (room.incomePerMin > 0) " · +${formatCompactNumber(room.incomePerMin)}/m" else "",
                color = TowerColors.TextMuted,
                fontSize = 11.sp,
            )
        }

        when {
            room.hasAlert -> {
                Button(
                    onClick = onFix,
                    colors = ButtonDefaults.buttonColors(containerColor = TowerColors.RedAlert, contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text("FIX", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
            room.isBusy -> {
                Button(
                    onClick = onSpeedUp,
                    enabled = gems >= room.speedUpGems,
                    colors = ButtonDefaults.buttonColors(containerColor = TowerColors.GemCyan, contentColor = TowerColors.NavyDeep),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text("${room.speedUpGems}💎", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
            room.canUpgrade -> {
                val canAfford = coins >= room.upgradeCost && hasFreeBuilder
                Button(
                    onClick = onUpgrade,
                    enabled = canAfford,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TowerColors.Green,
                        contentColor = TowerColors.NavyDeep,
                        disabledContainerColor = TowerColors.LockedGray,
                        disabledContentColor = TowerColors.TextMuted,
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text("Lv+${room.level + 1} ($${formatCompactNumber(room.upgradeCost)})", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
            else -> {
                Text("MAX", color = TowerColors.Gold, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}
