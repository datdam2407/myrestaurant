package com.skytower.tycoon.simulation

import java.io.File

/**
 * Persists [WorldState] as JSON in the app's private files dir.
 * Writes go to a temp file first and are then renamed, so a crash mid-write never corrupts the save.
 */
class SaveRepository(private val dir: File) {

    private val file get() = File(dir, SAVE_FILE)
    private val json = GameConfig.json

    fun exists(): Boolean = file.exists()

    /** Serialize while holding the world lock (cheap), then write outside of it. */
    fun encode(world: WorldState, now: Long): String = synchronized(world.lock) {
        world.lastSavedAt = now
        json.encodeToString(WorldState.serializer(), world)
    }

    fun write(text: String) {
        dir.mkdirs()
        val tmp = File(dir, "$SAVE_FILE.tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }

    fun save(world: WorldState, now: Long = System.currentTimeMillis()) = write(encode(world, now))

    fun load(): WorldState? = try {
        if (file.exists()) json.decodeFromString(WorldState.serializer(), file.readText()) else null
    } catch (t: Throwable) {
        // Corrupt or incompatible save: keep a copy for debugging and start fresh.
        file.copyTo(File(dir, "$SAVE_FILE.corrupt"), overwrite = true)
        null
    }

    fun delete() {
        file.delete()
    }

    companion object {
        const val SAVE_FILE = "world_save.json"
    }
}
