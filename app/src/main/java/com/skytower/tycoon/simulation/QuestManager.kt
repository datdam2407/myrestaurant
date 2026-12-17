package com.skytower.tycoon.simulation

/** Sequential tutorial quest chain driven by `initial_quests`. Callers must hold `world.lock`. */
class QuestManager(
    private val config: GameConfig,
    private val world: WorldState,
) {
    val total: Int get() = config.quests.size

    fun current(): QuestDef? = config.quests.getOrNull(world.questIndex)

    /** Current progress value toward [QuestDef.targetValue] (clamped). */
    fun progress(quest: QuestDef? = current()): Int {
        quest ?: return 0
        val raw = when (quest.targetType) {
            QuestTargetType.BUILD_ROOM ->
                world.allRooms().count { it.typeId == quest.targetId && it.isOperational }
            QuestTargetType.REACH_POPULATION -> world.population
            QuestTargetType.BUILD_FLOOR -> world.floorsAbove
            QuestTargetType.BUILD_ELEVATOR_HEIGHT -> TowerQueries.maxElevatorHeight(world)
            QuestTargetType.UPGRADE_ROOM ->
                world.allRooms().filter { it.isOperational }.maxOfOrNull { it.level } ?: 0
        }
        return raw.coerceIn(0, quest.targetValue)
    }

    fun isComplete(quest: QuestDef? = current()): Boolean =
        quest != null && progress(quest) >= quest.targetValue

    /** Grants rewards for the current quest if complete and advances the chain. */
    fun claim(): List<GameEvent> {
        val quest = current() ?: return emptyList()
        if (!isComplete(quest)) return emptyList()
        world.coins += quest.rewardCoins
        world.gems += quest.rewardGems
        world.questIndex += 1
        val events = mutableListOf<GameEvent>(GameEvent.QuestRewarded(quest.rewardCoins, quest.rewardGems, quest.rewardXp))
        events += Progression.addXp(config, world, quest.rewardXp.toLong())
        return events
    }
}
