package men.seeks.rps.listeners

import men.seeks.rps.spawn.SpawnManager
import men.seeks.rps.util.DebugLogger
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent

class PlayerJoinListener(
    private val spawnManager: SpawnManager,
    private val debug: DebugLogger
) : Listener {
    @EventHandler
    fun onJoin(event: PlayerJoinEvent) {
        val player = event.player
        val existing = spawnManager.getSpawn(player)

        if (existing == null) {
            if (!player.hasPlayedBefore()) {
                debug.logDebug("NEW PLAYER detected: ${player.name}. Assigning random first spawn.")
                spawnManager.setRandomFirstSpawn(player)
            } else {
                debug.logDebug("Spawn data missing for ${player.name}, but not a first join. Resetting.")
                spawnManager.resetSpawn(player)
            }
        } else {
            debug.logDebug("Persistent spawn exists for ${player.name}.")
            spawnManager.updateCompass(player, existing)
        }
    }
}
