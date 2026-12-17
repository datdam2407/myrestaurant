package com.skytower.tycoon

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.skytower.tycoon.engine.GameSurfaceView
import com.skytower.tycoon.ui.BottomNavBar
import com.skytower.tycoon.ui.BuildCatalogSheet
import com.skytower.tycoon.ui.MyRoomsDialog
import com.skytower.tycoon.ui.OfflineEarningsDialog
import com.skytower.tycoon.ui.QuestBanner
import com.skytower.tycoon.ui.QuestDetailDialog
import com.skytower.tycoon.ui.RoomInspectorSheet
import com.skytower.tycoon.ui.SkyTowerTheme
import com.skytower.tycoon.ui.TopHudBar
import com.skytower.tycoon.ui.TowerColors

class MainActivity : ComponentActivity() {

    private val viewModel: GameViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SkyTowerTheme {
                SkyTowerScreen(viewModel)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        viewModel.saveNow()
    }
}

@Composable
private fun SkyTowerScreen(viewModel: GameViewModel) {
    val state by viewModel.uiState.collectAsState()
    var surfaceRef by remember { mutableStateOf<GameSurfaceView?>(null) }

    LaunchedEffect(state.focusFloorRequest) {
        val req = state.focusFloorRequest ?: return@LaunchedEffect
        surfaceRef?.focusOnFloor(req.first)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Full-screen 60 FPS SurfaceView Game World
        AndroidView(
            factory = { ctx -> GameSurfaceView(ctx, viewModel).also { surfaceRef = it } },
            modifier = Modifier.fillMaxSize(),
        )

        // Top HUD + Quest Banner + Toast
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TopHudBar(state = state)
            QuestBanner(
                questState = state.quest,
                onOpenDetails = viewModel::openQuestDialog,
                onClaim = viewModel::claimCurrentQuest,
            )
            state.placementTypeId?.let { typeId ->
                val roomName = viewModel.config.roomTypeOrNull(typeId)?.name ?: typeId
                PlacementBanner(
                    roomName = roomName,
                    onCancel = viewModel::cancelPlacement,
                )
            }
            state.toastMessage?.let { msg ->
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .clip(RoundedCornerShape(10.dp))
                        .background(TowerColors.NavyDeep.copy(alpha = 0.92f))
                        .border(1.dp, TowerColors.Gold, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(msg, color = TowerColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Bottom overlays: Build sheet / Room Inspector / BottomNavBar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter),
        ) {
            when {
                state.showBuildSheet -> {
                    BuildCatalogSheet(
                        state = state,
                        roomTypes = viewModel.config.roomTypes,
                        onSelect = viewModel::selectRoomTypeToBuild,
                        onDismiss = viewModel::closeBuildMenu,
                    )
                }
                state.inspectedRoom != null -> {
                    RoomInspectorSheet(
                        room = state.inspectedRoom!!,
                        coins = state.coins,
                        gems = state.gems,
                        hasFreeBuilder = state.busyBuilders < state.maxBuilders,
                        onLevelUp = { viewModel.upgradeRoom(state.inspectedRoom!!.id) },
                        onSpeedUp = { viewModel.speedUpRoom(state.inspectedRoom!!.id) },
                        onDemolish = { viewModel.demolishRoom(state.inspectedRoom!!.id) },
                        onDismiss = viewModel::closeRoomInspector,
                    )
                }
                else -> {
                    BottomNavBar(
                        alertCount = state.alertCount,
                        onBuildClick = viewModel::openBuildMenu,
                        onRoomsClick = viewModel::openMyRooms,
                        onLockedClick = viewModel::showLockedFeatureToast,
                    )
                }
            }
        }

        // Modal Dialogs
        if (state.showMyRooms) {
            MyRoomsDialog(
                state = state,
                onFixRoom = viewModel::fixRoomIssue,
                onUpgradeRoom = viewModel::upgradeRoom,
                onSpeedUpRoom = viewModel::speedUpRoom,
                onDismiss = viewModel::closeMyRooms,
            )
        }
        if (state.showQuestDialog && state.quest != null) {
            QuestDetailDialog(
                questState = state.quest!!,
                onClaim = viewModel::claimCurrentQuest,
                onDismiss = viewModel::closeQuestDialog,
            )
        }
        state.offlineDialog?.let { offline ->
            OfflineEarningsDialog(
                data = offline,
                onCollect = viewModel::dismissOfflineDialog,
            )
        }
    }
}

@Composable
private fun PlacementBanner(roomName: String, onCancel: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(TowerColors.GreenDark.copy(alpha = 0.95f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            "Placing $roomName — tap a highlighted '+' slot",
            color = TowerColors.TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.height(1.dp))
        Button(
            onClick = onCancel,
            colors = ButtonDefaults.buttonColors(containerColor = TowerColors.NavyDeep, contentColor = TowerColors.TextPrimary),
            shape = RoundedCornerShape(8.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 2.dp),
            modifier = Modifier.height(28.dp),
        ) {
            Text("CANCEL", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}
