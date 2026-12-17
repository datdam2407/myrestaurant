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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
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
import com.skytower.tycoon.GameUiState
import com.skytower.tycoon.simulation.RoomCategory
import com.skytower.tycoon.simulation.RoomType

/** Bottom sheet for picking a room to construct, either directly in a tapped slot or via placement mode. */
@Composable
fun BuildCatalogSheet(
    state: GameUiState,
    roomTypes: List<RoomType>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val targetFloor = state.pendingSlot?.first
    val defaultTab = if (targetFloor != null && targetFloor < 0) RoomCategory.SUPPLY else RoomCategory.HOME
    var selectedCategory by remember(targetFloor) { mutableStateOf(defaultTab) }

    val filtered = roomTypes.filter { it.category == selectedCategory }

    Surface(
        color = TowerColors.NavyCard,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.5.dp, TowerColors.NavyBorder, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    val slotHint = state.pendingSlot?.let { (f, s) ->
                        val fLabel = if (f < 0) "B${-f}" else "F${f + 1}"
                        "Build on $fLabel · Slot ${s + 1}"
                    } ?: "Build Catalog"
                    Text(slotHint, color = TowerColors.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        "Free Builders: ${(state.maxBuilders - state.busyBuilders).coerceAtLeast(0)}/${state.maxBuilders}",
                        color = TowerColors.TextMuted,
                        fontSize = 11.sp,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TowerColors.TextMuted)
                }
            }

            Spacer(Modifier.height(8.dp))

            // Category filter tabs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                RoomCategory.entries.forEach { cat ->
                    val active = cat == selectedCategory
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) TowerColors.Gold else TowerColors.NavyPanel)
                            .clickable { selectedCategory = cat }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = cat.name,
                            color = if (active) TowerColors.NavyDeep else TowerColors.TextMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.height(250.dp),
            ) {
                items(filtered, key = { it.id }) { room ->
                    val locked = state.level < room.unlockLevel
                    val slotAllowed = targetFloor == null || room.allowedOn(targetFloor)
                    val affordable = state.coins >= room.buildCost
                    val canBuildNow = !locked && slotAllowed

                    BuildRoomCard(
                        room = room,
                        locked = locked,
                        slotAllowed = slotAllowed,
                        affordable = affordable,
                        onClick = { if (canBuildNow) onSelect(room.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun BuildRoomCard(
    room: RoomType,
    locked: Boolean,
    slotAllowed: Boolean,
    affordable: Boolean,
    onClick: () -> Unit,
) {
    val swatchColor = try {
        Color(android.graphics.Color.parseColor(room.colorHex))
    } catch (_: Throwable) {
        TowerColors.NavyBorder
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(TowerColors.NavyPanel)
            .border(1.dp, TowerColors.NavyBorder, RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(swatchColor)
                .border(1.5.dp, TowerColors.NavyDeep, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (locked) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = TowerColors.NavyDeep)
            } else {
                Text(
                    room.name.take(2).uppercase(),
                    color = TowerColors.NavyDeep,
                    fontWeight = FontWeight.Black,
                    fontSize = 14.sp,
                )
            }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(room.name, color = TowerColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                if (room.isBasementOnly) {
                    Text(
                        "BASEMENT",
                        color = TowerColors.PurpleBasement,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }
            val stats = buildList {
                if (room.baseIncomePerMin > 0) add("+${room.baseIncomePerMin.toInt()}/m")
                if (room.populationDelta > 0) add("+${room.populationDelta} pop")
                if (room.builderDelta > 0) add("+${room.builderDelta} builder")
                if (room.powerDelta != 0) add("${if (room.powerDelta > 0) "+" else ""}${room.powerDelta}⚡")
                if (room.waterDelta != 0) add("${if (room.waterDelta > 0) "+" else ""}${room.waterDelta}💧")
                add(formatDuration(room.buildTimeSec))
            }.joinToString(" · ")
            Text(stats, color = TowerColors.TextMuted, fontSize = 10.sp)
            if (!slotAllowed) {
                Text(
                    if (room.isBasementOnly) "Requires basement slot (B1+)" else "Requires above-ground floor (F1+)",
                    color = TowerColors.RedAlert,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        Button(
            onClick = onClick,
            enabled = !locked && slotAllowed,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (affordable) TowerColors.Green else TowerColors.GoldDark,
                contentColor = TowerColors.NavyDeep,
                disabledContainerColor = TowerColors.LockedGray,
                disabledContentColor = TowerColors.TextMuted,
            ),
            shape = RoundedCornerShape(10.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Text(
                text = if (locked) "Lv.${room.unlockLevel}" else "$${formatCompactNumber(room.buildCost)}",
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
            )
        }
    }
}
