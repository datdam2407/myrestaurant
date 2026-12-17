package com.skytower.tycoon.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.ShoppingBag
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

/**
 * 5-slot Dark Navy Bottom Navigation Bar:
 *  1. BUILD (primary active)
 *  2. ROOMS (with red badge counting rooms in NO_POWER / NO_WATER)
 *  3..5. Locked future modules (SHOP, STAFF, CITY)
 */
@Composable
fun BottomNavBar(
    alertCount: Int,
    onBuildClick: () -> Unit,
    onRoomsClick: () -> Unit,
    onLockedClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(TowerColors.NavyDeep.copy(alpha = 0.96f))
            .border(1.dp, TowerColors.NavyBorder)
            .navigationBarsPadding()
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NavItemButton(
            label = "BUILD",
            icon = Icons.Rounded.Construction,
            accent = TowerColors.Gold,
            locked = false,
            badgeCount = 0,
            onClick = onBuildClick,
            modifier = Modifier.weight(1.15f),
        )
        NavItemButton(
            label = "ROOMS",
            icon = Icons.Rounded.Apartment,
            accent = TowerColors.GemCyan,
            locked = false,
            badgeCount = alertCount,
            onClick = onRoomsClick,
            modifier = Modifier.weight(1.15f),
        )
        NavItemButton(
            label = "SHOP",
            icon = Icons.Rounded.ShoppingBag,
            accent = TowerColors.LockedGray,
            locked = true,
            badgeCount = 0,
            onClick = { onLockedClick("Shop") },
            modifier = Modifier.weight(0.9f),
        )
        NavItemButton(
            label = "STAFF",
            icon = Icons.Rounded.Badge,
            accent = TowerColors.LockedGray,
            locked = true,
            badgeCount = 0,
            onClick = { onLockedClick("Staff") },
            modifier = Modifier.weight(0.9f),
        )
        NavItemButton(
            label = "CITY",
            icon = Icons.Rounded.Public,
            accent = TowerColors.LockedGray,
            locked = true,
            badgeCount = 0,
            onClick = { onLockedClick("City Map") },
            modifier = Modifier.weight(0.9f),
        )
    }
}

@Composable
private fun NavItemButton(
    label: String,
    icon: ImageVector,
    accent: Color,
    locked: Boolean,
    badgeCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (locked) Color(0xFF131B36) else TowerColors.NavyPanel
    val border = if (locked) TowerColors.NavyBorder.copy(alpha = 0.45f) else accent.copy(alpha = 0.75f)

    Box(modifier = modifier, contentAlignment = Alignment.TopEnd) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(bg)
                .border(1.4.dp, border, RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Box(contentAlignment = Alignment.BottomEnd) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (locked) TowerColors.LockedGray else accent,
                    modifier = Modifier.size(22.dp),
                )
                if (locked) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Locked",
                        tint = TowerColors.TextMuted,
                        modifier = Modifier
                            .size(12.dp)
                            .offset(x = 4.dp, y = 2.dp),
                    )
                }
            }
            Text(
                text = label,
                color = if (locked) TowerColors.LockedGray else TowerColors.TextPrimary,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
            )
        }

        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .offset(x = 3.dp, y = (-5).dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(TowerColors.RedAlert)
                    .border(1.5.dp, TowerColors.NavyDeep, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (badgeCount > 9) "9+" else "$badgeCount",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }
    }
}
