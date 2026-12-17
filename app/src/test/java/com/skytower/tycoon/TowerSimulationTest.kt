package com.skytower.tycoon

import com.skytower.tycoon.engine.Camera2D
import com.skytower.tycoon.simulation.BuildResult
import com.skytower.tycoon.simulation.BuilderManager
import com.skytower.tycoon.simulation.EconomyEngine
import com.skytower.tycoon.simulation.GameConfig
import com.skytower.tycoon.simulation.QuestManager
import com.skytower.tycoon.simulation.RoomStatus
import com.skytower.tycoon.simulation.SaveRepository
import com.skytower.tycoon.simulation.WorldState
import com.skytower.tycoon.ui.formatCompactNumber
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class TowerSimulationTest {

    private fun loadConfig(): GameConfig {
        val path = File("src/main/assets/game_config.json")
        assertTrue("game_config.json must exist at ${path.absolutePath}", path.exists())
        return GameConfig.parse(path.readText())
    }

    @Test
    fun configHas8RoomsAnd10Quests() {
        val cfg = loadConfig()
        assertEquals(8, cfg.roomTypes.size)
        assertEquals(10, cfg.quests.size)
        assertTrue(cfg.roomType("diesel_generator").isBasementOnly)
        assertFalse(cfg.roomType("studio").isBasementOnly)
    }

    @Test
    fun economyPowerShortageDisablesNewestRoomOnly() {
        val cfg = loadConfig()
        var now = 1_000_000L
        val world = WorldState.newGame(cfg, now)
        world.coins = 5000.0
        val economy = EconomyEngine(cfg, world)
        val builder = BuilderManager(cfg, world, economy) { now }

        // Starting base power = 2, base water = 2. Build 3 Studios (each uses 1 power, 1 water).
        val r1 = (builder.startBuild("studio", 0, 0) as BuildResult.Success).room!!
        now += 10_000L; builder.update(now)

        val r2 = (builder.startBuild("studio", 0, 1) as BuildResult.Success).room!!
        now += 10_000L; builder.update(now)

        val r3 = (builder.startBuild("studio", 0, 2) as BuildResult.Success).room!!
        now += 10_000L; builder.update(now)

        assertEquals(2, world.totalPower)
        assertEquals(3, world.usedPower)
        assertEquals(RoomStatus.ACTIVE, r1.status)
        assertEquals(RoomStatus.ACTIVE, r2.status)
        assertEquals(RoomStatus.NO_POWER, r3.status)

        // Only 2 active studios generate income: 2 * 30 / 60 = 1.0 coin/sec.
        assertEquals(1.0, economy.totalIncomePerSecond(), 1e-6)

        // Build Diesel Generator in basement B1 (-1, 0) -> adds +6 power, now r3 should hit NO_WATER!
        assertTrue(builder.startBuild("diesel_generator", -1, 0).ok)
        now += 20_000L; builder.update(now)
        assertEquals(8, world.totalPower)
        assertEquals(RoomStatus.NO_WATER, r3.status)

        // Build Water Pump in basement B1 (-1, 1) -> adds +6 water, all 3 studios become ACTIVE.
        assertTrue(builder.startBuild("water_pump", -1, 1).ok)
        now += 20_000L; builder.update(now)
        assertEquals(RoomStatus.ACTIVE, r3.status)
        assertEquals(1.5, economy.totalIncomePerSecond(), 1e-6)
    }

    @Test
    fun offlineEarningsCapsAtMaxHours() {
        val cfg = loadConfig()
        var now = 1_000_000L
        val world = WorldState.newGame(cfg, now)
        val economy = EconomyEngine(cfg, world)
        val builder = BuilderManager(cfg, world, economy) { now }

        // 1 Small Office -> 60/min = 1.0/sec.
        assertTrue(builder.startBuild("small_office", 0, 0).ok)
        now += 10_000L; builder.update(now)

        // 1 hour away -> 3600 * 1.0 * 0.5 = 1800 coins.
        assertEquals(1800.0, economy.calculateOfflineEarnings(now, now + 3_600_000L), 1e-6)
        // 24 hours away -> capped at 8 hours -> 28800 * 1.0 * 0.5 = 14400 coins.
        assertEquals(14400.0, economy.calculateOfflineEarnings(now, now + 86_400_000L), 1e-6)
    }

    @Test
    fun builderLimitSpeedUpAndQuestsWork() {
        val cfg = loadConfig()
        var now = 2_000_000L
        val world = WorldState.newGame(cfg, now)
        val economy = EconomyEngine(cfg, world)
        val builder = BuilderManager(cfg, world, economy) { now }
        val quests = QuestManager(cfg, world)

        // Quest 1: Build a Studio
        assertEquals("q_01", quests.current()?.id)
        val studio = (builder.startBuild("studio", 0, 0) as BuildResult.Success).room!!

        // Second build blocked while the 1 starting builder is busy
        assertEquals(BuildResult.NoFreeBuilder, builder.startBuild("small_office", 0, 1))

        // Speed up with gems
        val gemsBefore = world.gems
        assertTrue(builder.speedUpWithGems(studio.id).ok)
        assertTrue(world.gems < gemsBefore)
        builder.update(now)

        assertTrue(quests.isComplete())
        val claimed = quests.claim()
        assertTrue(claimed.isNotEmpty())
        assertEquals("q_02", quests.current()?.id)
    }

    @Test
    fun saveRepositoryRoundTripsWorldState() {
        val cfg = loadConfig()
        val now = 5_000_000L
        val world = WorldState.newGame(cfg, now)
        val economy = EconomyEngine(cfg, world)
        val builder = BuilderManager(cfg, world, economy) { now }
        assertTrue(builder.startBuild("studio", 0, 0).ok)

        val tmpDir = Files.createTempDirectory("skytower_save_test").toFile()
        try {
            val repo = SaveRepository(tmpDir)
            repo.save(world, now)
            val restored = repo.load()
            assertNotNull(restored)
            assertEquals(world.coins, restored!!.coins, 1e-6)
            assertEquals(1, restored.allRooms().size)
            assertEquals("studio", restored.roomAt(0, 0)?.typeId)
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun camera2DScreenWorldConversionAndZoomClamp() {
        val cam = Camera2D()
        cam.setViewport(1080, 1920, 466f)
        cam.setBounds(-500f, -1000f, 1000f, 1000f)
        cam.lookAt(200f, -60f)

        // Clamp bounds 0.6x .. 2.0x
        cam.zoomAt(5.0f, 540f, 960f)
        assertEquals(Camera2D.MAX_ZOOM, cam.zoom, 1e-4f)
        cam.zoomAt(0.1f, 540f, 960f)
        assertEquals(Camera2D.MIN_ZOOM, cam.zoom, 1e-4f)

        // Round-trip screen -> world -> screen
        val sx = 320f
        val sy = 710f
        val wx = cam.screenToWorldX(sx)
        val wy = cam.screenToWorldY(sy)
        assertEquals(sx, cam.worldToScreenX(wx), 1e-3f)
        assertEquals(sy, cam.worldToScreenY(wy), 1e-3f)
    }

    @Test
    fun compactNumberFormatting() {
        assertEquals("500", formatCompactNumber(500.0))
        assertEquals("4.17K", formatCompactNumber(4170.0))
        assertEquals("1.2M", formatCompactNumber(1_200_000.0))
    }
}
