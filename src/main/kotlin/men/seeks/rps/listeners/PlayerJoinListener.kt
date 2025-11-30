// src/main/kotlin/men/seeks/rps/listeners/PlayerJoinListener.kt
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

            // Check 1: True first-time join (Bukkit check)
            if (!player.hasPlayedBefore()) {
                debug.logDebug("NEW PLAYER detected: ${player.name}. Assigning secure random first spawn.")

                // Triggers the ASYNC spawn finder. isFirstJoin=true
                spawnManager.setRandomFirstSpawn(player)

            } else {
                debug.logDebug("Spawn data missing for ${player.name}, but not a first join. Resetting to default.")
                // Triggers the ASYNC spawn finder. isFirstJoin=false (normal reset)
                spawnManager.resetSpawn(player)
            }
        } else {
            debug.logDebug("Persistent spawn exists for ${player.name}.")
            // Add logic here to ensure spawn is safe/loaded if desired:
            // spawnManager.rerollIfUnsafe(player)
        }
    }
}