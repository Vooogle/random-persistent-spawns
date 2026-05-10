package men.seeks.rps.listeners

import men.seeks.rps.data.SpawnDatabase
import men.seeks.rps.util.DebugLogger
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.spigotmc.event.player.PlayerSpawnLocationEvent

class PlayerSpawnLocationListener(
    private val database: SpawnDatabase,
    private val debug: DebugLogger
) : Listener {

    @EventHandler(priority = EventPriority.HIGHEST)
    fun onSpawnLocation(event: PlayerSpawnLocationEvent) {
        val spawn = database.getSpawn(event.player.uniqueId)
        if (spawn != null) {
            event.spawnLocation = spawn
            debug.logDebug("Set join location for ${event.player.name} to stored spawn at ${spawn.blockX},${spawn.blockY},${spawn.blockZ}")
        }
    }
}
