package com.skytower.tycoon

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.skytower.tycoon.engine.WorldBridge
import com.skytower.tycoon.simulation.BuildResult
import com.skytower.tycoon.simulation.BuilderManager
import com.skytower.tycoon.simulation.EconomyEngine
import com.skytower.tycoon.simulation.GameConfig
import com.skytower.tycoon.simulation.GameEvent
import com.skytower.tycoon.simulation.Progression
import com.skytower.tycoon.simulation.QuestDef
import com.skytower.tycoon.simulation.QuestManager
import com.skytower.tycoon.simulation.Room
import com.skytower.tycoon.simulation.RoomCategory
import com.skytower.tycoon.simulation.RoomStatus
import com.skytower.tycoon.simulation.RoomType
import com.skytower.tycoon.simulation.SaveRepository
import com.skytower.tycoon.simulation.WorldState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.roundToLong

data class RoomUiItem(
    val id: Long,
    val type: RoomType,
    val floorIndex: Int,
    val floorLabel: String,
    val slotIndex: Int,
    val level: Int,
    val status: RoomStatus,
    val isUpgrading: Boolean,
    val incomePerMin: Double,
    val nextIncomePerMin: Double,
    val upgradeCost: Double,
    val remainingSec: Double,
    val totalSec: Double,
    val speedUpGems: Int,
    val demolishRefund: Double,
) {
    val hasAlert: Boolean get() = status == RoomStatus.NO_POWER || status == RoomStatus.NO_WATER
    val isBusy: Boolean get() = status == RoomStatus.UNDER_CONSTRUCTION || isUpgrading
    val canUpgrade: Boolean get() = !isBusy && level < type.maxLevel
}

data class QuestUiState(
    val quest: QuestDef,
    val index: Int,
    val total: Int,
    val progress: Int,
    val completed: Boolean,
)

data class OfflineEarningsDialogState(
    val earnedCoins: Double,
    val elapsedSeconds: Long,
)

data class GameUiState(
    val coins: Double = 0.0,
    val gems: Int = 0,
    val level: Int = 1,
    val xp: Long = 0,
    val xpForNext: Long = 100,
    val population: Int = 0,
    val totalPower: Int = 0,
    val usedPower: Int = 0,
    val totalWater: Int = 0,
    val usedWater: Int = 0,
    val maxBuilders: Int = 1,
    val busyBuilders: Int = 0,
    val incomePerMin: Double = 0.0,
    val rooms: List<RoomUiItem> = emptyList(),
    val alertCount: Int = 0,
    val quest: QuestUiState? = null,
    val nextFloorCost: Double = 400.0,
    val nextBasementCost: Double = 500.0,
    val placementTypeId: String? = null,
    val pendingSlot: Pair<Int, Int>? = null,
    val showBuildSheet: Boolean = false,
    val inspectedRoomId: Long? = null,
    val showMyRooms: Boolean = false,
    val showQuestDialog: Boolean = false,
    val offlineDialog: OfflineEarningsDialogState? = null,
    val toastMessage: String? = null,
    val focusFloorRequest: Pair<Int, Long>? = null,
) {
    val inspectedRoom: RoomUiItem? get() = inspectedRoomId?.let { id -> rooms.firstOrNull { it.id == id } }
}

/**
 * Central state coordinator connecting the Kotlin/Java simulation, JSON SaveRepository,
 * 60 FPS SurfaceView (via [WorldBridge]), and Jetpack Compose HUD (via [uiState]).
 */
class GameViewModel(application: Application) : AndroidViewModel(application), WorldBridge {

    override val config: GameConfig = run {
        val raw = application.assets.open("game_config.json").bufferedReader().use { it.readText() }
        GameConfig.parse(raw)
    }

    private val saveRepo = SaveRepository(application.filesDir)
    override val world: WorldState

    private val economy: EconomyEngine
    private val builder: BuilderManager
    private val quests: QuestManager

    private val renderEvents = ConcurrentLinkedQueue<GameEvent>()

    private val _uiState = MutableStateFlow(GameUiState())
    val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()

    @Volatile
    override var placementTypeId: String? = null
        private set

    private var pendingSlot: Pair<Int, Int>? = null
    private var showBuildSheet = false
    private var inspectedRoomId: Long? = null
    private var showMyRooms = false
    private var showQuestDialog = false
    private var offlineDialog: OfflineEarningsDialogState? = null
    private var toastMessage: String? = null
    private var toastClearedAt: Long = 0L
    private var focusFloorRequest: Pair<Int, Long>? = null

    init {
        val now = System.currentTimeMillis()
        val loaded = saveRepo.load()
        world = loaded ?: WorldState.newGame(config, now)
        economy = EconomyEngine(config, world)
        builder = BuilderManager(config, world, economy)
        quests = QuestManager(config, world)

        synchronized(world.lock) {
            economy.recomputeResources()
            builder.update(now)
            if (loaded != null && world.lastSavedAt > 0L) {
                val elapsedSec = ((now - world.lastSavedAt) / 1000L).coerceAtLeast(0L)
                val offlineCoins = economy.calculateOfflineEarnings(world.lastSavedAt, now)
                if (offlineCoins >= 1.0 && elapsedSec >= 30L) {
                    world.coins += offlineCoins
                    world.totalCoinsEarned += offlineCoins
                    offlineDialog = OfflineEarningsDialogState(offlineCoins, elapsedSec)
                }
            }
        }
        publishUi(now)
        startSimulationLoop()
        startAutoSaveLoop()
    }

    override fun pollRenderEvent(): GameEvent? = renderEvents.poll()

    private fun startSimulationLoop() {
        viewModelScope.launch(Dispatchers.Default) {
            while (true) {
                delay(1_000L)
                val now = System.currentTimeMillis()
                synchronized(world.lock) {
                    val completed = builder.update(now)
                    for (ev in completed) {
                        renderEvents.add(ev)
                    }
                    economy.tick(1.0) { room, amount ->
                        renderEvents.add(GameEvent.IncomePopup(room.floorIndex, room.slotIndex, amount))
                    }
                }
                if (toastMessage != null && now >= toastClearedAt) {
                    toastMessage = null
                }
                publishUi(now)
            }
        }
    }

    private fun startAutoSaveLoop() {
        val intervalMs = (config.economy.autosaveIntervalSec * 1000.0).roundToLong().coerceAtLeast(5_000L)
        viewModelScope.launch(Dispatchers.IO) {
            while (true) {
                delay(intervalMs)
                saveNowSync()
            }
        }
    }

    fun saveNow() {
        viewModelScope.launch(Dispatchers.IO) { saveNowSync() }
    }

    private fun saveNowSync() {
        try {
            saveRepo.save(world)
        } catch (_: Throwable) {
            // Keep running even if storage is temporarily unavailable.
        }
    }

    // ------------------------------------------------------------------ WorldBridge callbacks

    override fun onEmptySlotTapped(floorIndex: Int, slotIndex: Int) {
        val typeToPlace = placementTypeId
        if (typeToPlace != null) {
            tryBuild(typeToPlace, floorIndex, slotIndex)
            return
        }
        // Open build sheet pre-bound to this slot so the player can pick a room immediately.
        pendingSlot = floorIndex to slotIndex
        showBuildSheet = true
        inspectedRoomId = null
        publishUi()
    }

    override fun onRoomTapped(roomId: Long) {
        placementTypeId = null
        pendingSlot = null
        showBuildSheet = false
        inspectedRoomId = roomId
        publishUi()
    }

    override fun onCraneTapped() {
        val res = synchronized(world.lock) {
            val cost = economy.nextFloorCost()
            val r = builder.buildFloor()
            if (r.ok) {
                val xpGain = (cost * config.economy.xpPerCoinSpent).roundToLong().coerceAtLeast(10L)
                Progression.addXp(config, world, xpGain).forEach { renderEvents.add(it) }
            }
            r
        }
        when (res) {
            is BuildResult.Success -> {
                val top = synchronized(world.lock) { world.floorsAbove }
                showToast("Constructed Floor F$top!")
                saveNow()
            }
            BuildResult.NotEnoughCoins -> showToast("Not enough coins for next floor")
            BuildResult.MaxFloors -> showToast("Max tower height reached")
            else -> Unit
        }
        publishUi()
    }

    override fun onDigTapped() {
        val res = synchronized(world.lock) {
            val cost = economy.nextBasementCost()
            val r = builder.digBasement()
            if (r.ok) {
                val xpGain = (cost * config.economy.xpPerCoinSpent).roundToLong().coerceAtLeast(10L)
                Progression.addXp(config, world, xpGain).forEach { renderEvents.add(it) }
            }
            r
        }
        when (res) {
            is BuildResult.Success -> {
                val b = synchronized(world.lock) { world.basements }
                showToast("Excavated Basement B$b!")
                saveNow()
            }
            BuildResult.NotEnoughCoins -> showToast("Not enough coins to dig basement")
            BuildResult.MaxFloors -> showToast("Max basement depth reached")
            else -> Unit
        }
        publishUi()
    }

    // ------------------------------------------------------------------ UI Actions

    fun openBuildMenu() {
        pendingSlot = null
        placementTypeId = null
        inspectedRoomId = null
        showMyRooms = false
        showBuildSheet = true
        publishUi()
    }

    fun closeBuildMenu() {
        showBuildSheet = false
        pendingSlot = null
        publishUi()
    }

    fun cancelPlacement() {
        placementTypeId = null
        publishUi()
    }

    fun selectRoomTypeToBuild(typeId: String) {
        val slot = pendingSlot
        if (slot != null) {
            tryBuild(typeId, slot.first, slot.second)
        } else {
            // Enter placement mode so the player taps any highlighted "+" slot in the tower.
            val type = config.roomTypeOrNull(typeId) ?: return
            val level = synchronized(world.lock) { world.level }
            if (level < type.unlockLevel) {
                showToast("Unlocks at Level ${type.unlockLevel}")
                publishUi()
                return
            }
            placementTypeId = typeId
            showBuildSheet = false
            val hint = if (type.isBasementOnly) "Tap a purple '+' slot in the basement" else "Tap a green '+' slot to build ${type.name}"
            showToast(hint)
            publishUi()
        }
    }

    private fun tryBuild(typeId: String, floorIndex: Int, slotIndex: Int) {
        val type = config.roomTypeOrNull(typeId) ?: return
        val res = synchronized(world.lock) {
            val r = builder.startBuild(typeId, floorIndex, slotIndex)
            if (r is BuildResult.Success) {
                renderEvents.add(GameEvent.Spent(floorIndex, slotIndex, type.buildCost))
                val xpGain = (type.buildCost * config.economy.xpPerCoinSpent).roundToLong().coerceAtLeast(5L)
                Progression.addXp(config, world, xpGain).forEach { renderEvents.add(it) }
            }
            r
        }
        when (res) {
            is BuildResult.Success -> {
                showBuildSheet = false
                pendingSlot = null
                placementTypeId = null
                showToast("Building ${type.name}...")
                saveNow()
            }
            BuildResult.NotEnoughCoins -> showToast("Not enough coins ($${type.buildCost.toInt()} needed)")
            BuildResult.NoFreeBuilder -> showToast("All builders busy! Build a Crew Room or Speed Up.")
            BuildResult.Locked -> showToast("Unlocks at Level ${type.unlockLevel}")
            BuildResult.InvalidSlot -> showToast(
                if (type.isBasementOnly) "${type.name} can only be built in basements (B1+)"
                else "${type.name} must be built above ground (F1+)",
            )
            BuildResult.SlotOccupied -> showToast("Slot already occupied")
            else -> Unit
        }
        publishUi()
    }

    fun closeRoomInspector() {
        inspectedRoomId = null
        publishUi()
    }

    fun upgradeRoom(roomId: Long) {
        val res = synchronized(world.lock) {
            val room = world.findRoom(roomId)
            val cost = room?.let { economy.upgradeCost(config.roomType(it.typeId), it.level) } ?: 0.0
            val r = builder.startUpgrade(roomId)
            if (r is BuildResult.Success && room != null) {
                renderEvents.add(GameEvent.Spent(room.floorIndex, room.slotIndex, cost))
                val xpGain = (cost * config.economy.xpPerCoinSpent).roundToLong().coerceAtLeast(5L)
                Progression.addXp(config, world, xpGain).forEach { renderEvents.add(it) }
            }
            r
        }
        when (res) {
            is BuildResult.Success -> {
                showToast("Upgrading room...")
                saveNow()
            }
            BuildResult.NotEnoughCoins -> showToast("Not enough coins to upgrade")
            BuildResult.NoFreeBuilder -> showToast("No free builder available")
            BuildResult.MaxLevel -> showToast("Room is already at max level")
            BuildResult.Busy -> showToast("Room is already busy")
            else -> Unit
        }
        publishUi()
    }

    fun speedUpRoom(roomId: Long) {
        val now = System.currentTimeMillis()
        val res = synchronized(world.lock) {
            val r = builder.speedUpWithGems(roomId)
            if (r.ok) {
                builder.update(now).forEach { renderEvents.add(it) }
            }
            r
        }
        when (res) {
            is BuildResult.Success -> {
                showToast("Construction finished instantly!")
                saveNow()
            }
            BuildResult.NotEnoughGems -> showToast("Not enough gems")
            else -> Unit
        }
        publishUi()
    }

    fun demolishRoom(roomId: Long) {
        val refund = synchronized(world.lock) { builder.demolish(roomId) }
        inspectedRoomId = null
        showToast("Room removed (+$${refund.toInt()} refunded)")
        saveNow()
        publishUi()
    }

    fun openMyRooms() {
        showMyRooms = true
        showBuildSheet = false
        inspectedRoomId = null
        publishUi()
    }

    fun closeMyRooms() {
        showMyRooms = false
        publishUi()
    }

    /** Quick FIX action from My Rooms dialog: guides player directly to basement supply placement. */
    fun fixRoomIssue(room: RoomUiItem) {
        showMyRooms = false
        when (room.status) {
            RoomStatus.NO_POWER -> {
                placementTypeId = "diesel_generator"
                focusFloorRequest = -1 to System.currentTimeMillis()
                showToast("Tap a purple '+' basement slot to place a Diesel Generator")
            }
            RoomStatus.NO_WATER -> {
                placementTypeId = "water_pump"
                focusFloorRequest = -1 to System.currentTimeMillis()
                showToast("Tap a purple '+' basement slot to place a Water Pump")
            }
            else -> {
                focusFloorRequest = room.floorIndex to System.currentTimeMillis()
                inspectedRoomId = room.id
            }
        }
        publishUi()
    }

    fun openQuestDialog() {
        showQuestDialog = true
        publishUi()
    }

    fun closeQuestDialog() {
        showQuestDialog = false
        publishUi()
    }

    fun claimCurrentQuest() {
        val events = synchronized(world.lock) { quests.claim() }
        if (events.isNotEmpty()) {
            events.forEach { renderEvents.add(it) }
            showQuestDialog = false
            showToast("Quest Completed! Rewards claimed!")
            saveNow()
            publishUi()
        }
    }

    fun dismissOfflineDialog() {
        offlineDialog = null
        publishUi()
    }

    fun showLockedFeatureToast(name: String) {
        showToast("$name unlocks in a future update!")
        publishUi()
    }

    private fun showToast(msg: String) {
        toastMessage = msg
        toastClearedAt = System.currentTimeMillis() + 2_600L
    }

    private fun publishUi(now: Long = System.currentTimeMillis()) {
        val snapshot = synchronized(world.lock) {
            val allRooms = world.allRooms().map { r -> mapRoom(r, now) }
            val currentQuest = quests.current()?.let { q ->
                val prog = quests.progress(q)
                QuestUiState(
                    quest = q,
                    index = world.questIndex,
                    total = quests.total,
                    progress = prog,
                    completed = prog >= q.targetValue,
                )
            }
            GameUiState(
                coins = world.coins,
                gems = world.gems,
                level = world.level,
                xp = world.xp,
                xpForNext = Progression.xpForNextLevel(config, world.level),
                population = world.population,
                totalPower = world.totalPower,
                usedPower = world.usedPower,
                totalWater = world.totalWater,
                usedWater = world.usedWater,
                maxBuilders = world.maxBuilders,
                busyBuilders = world.busyBuilders,
                incomePerMin = economy.totalIncomePerSecond() * 60.0,
                rooms = allRooms,
                alertCount = allRooms.count { it.hasAlert },
                quest = currentQuest,
                nextFloorCost = economy.nextFloorCost(),
                nextBasementCost = economy.nextBasementCost(),
                placementTypeId = placementTypeId,
                pendingSlot = pendingSlot,
                showBuildSheet = showBuildSheet,
                inspectedRoomId = inspectedRoomId,
                showMyRooms = showMyRooms,
                showQuestDialog = showQuestDialog,
                offlineDialog = offlineDialog,
                toastMessage = toastMessage,
                focusFloorRequest = focusFloorRequest,
            )
        }
        _uiState.value = snapshot
    }

    private fun mapRoom(r: Room, now: Long): RoomUiItem {
        val type = config.roomType(r.typeId)
        val floorLabel = if (r.floorIndex < 0) "B${-r.floorIndex}" else "F${r.floorIndex + 1}"
        val inc = economy.incomePerMinute(type, r.level)
        val nextInc = if (r.level < type.maxLevel) economy.incomePerMinute(type, r.level + 1) else inc
        val upCost = if (r.level < type.maxLevel) economy.upgradeCost(type, r.level) else 0.0
        val refund = if (r.isConstructing) type.buildCost else type.buildCost * config.economy.demolishRefundRate
        return RoomUiItem(
            id = r.id,
            type = type,
            floorIndex = r.floorIndex,
            floorLabel = floorLabel,
            slotIndex = r.slotIndex,
            level = r.level,
            status = r.status,
            isUpgrading = r.isUpgrading,
            incomePerMin = inc,
            nextIncomePerMin = nextInc,
            upgradeCost = upCost,
            remainingSec = builder.remainingSec(r, now),
            totalSec = builder.totalSec(r),
            speedUpGems = builder.speedUpCost(r.id),
            demolishRefund = refund,
        )
    }
}
