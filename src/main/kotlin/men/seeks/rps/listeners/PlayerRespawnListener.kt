package men.seeks.rps.listeners

import men.seeks.rps.spawn.SpawnGenerator
import men.seeks.rps.spawn.SpawnManager
import men.seeks.rps.util.DebugLogger
import org.bukkit.Location
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerRespawnEvent

class PlayerRespawnListener(
    private val spawnManager: SpawnManager,
    private val generator: SpawnGenerator,
    private val debug: DebugLogger
) : Listener {
    @EventHandler
    fun onRespawn(event: PlayerRespawnEvent) {
        val player = event.player

        if (event.isBedSpawn || event.isAnchorSpawn) {
            debug.logDebug("Vanilla respawn for ${player.name} (bed/anchor)")
            return
        }

        val spawn = spawnManager.getSpawn(player)
        if (spawn != null) {
            val rerolled = spawnManager.rerollIfUnsafe(player)
            val finalLoc: Location = if (rerolled) {
                spawnManager.getSpawn(player) ?: spawn
            } else {
                generator.ensureSafeAboveHighest(spawn)
            }
            event.respawnLocation = finalLoc
            spawnManager.updateCompass(player, finalLoc)
            debug.logDebug("Set persistent respawn for ${player.name} at ${finalLoc.blockX},${finalLoc.blockY},${finalLoc.blockZ}")
        } else {
            debug.logDebug("No persistent spawn for ${player.name}; using world spawn")
        }
    }
}
