package men.seeks.rps.listeners

import men.seeks.rps.spawn.SpawnManager
import men.seeks.rps.util.DebugLogger
import org.bukkit.Location
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerRespawnEvent

class PlayerRespawnListener(
    private val spawnManager: SpawnManager,
    private val debug: DebugLogger
) : Listener {
    @EventHandler
    fun onRespawn(event: PlayerRespawnEvent) {
        val player = event.player

        // Paper provides getRespawnLocation() which is always non-null (bed, anchor, or world spawn).
        val vanillaRespawn: Location = event.respawnLocation

        // If the player has a bed/anchor set, respect it.
        if (player.respawnLocation != null) {
            debug.logDebug("Vanilla respawn for ${player.name} at ${vanillaRespawn.blockX},${vanillaRespawn.blockY},${vanillaRespawn.blockZ}")
            return
        }

        // Otherwise, use persistent spawn
        val spawn = spawnManager.getSpawn(player)
        if (spawn != null) {
            val rerolled = spawnManager.rerollIfUnsafe(player)
            val final: Location = if (rerolled) spawnManager.getSpawn(player)!! else spawnManager.ensureSafeAboveHighest(spawn)
            event.respawnLocation = final
            debug.logDebug("Set persistent respawn for ${player.name} at ${final.blockX},${final.blockY},${final.blockZ}")
        } else {
            debug.logDebug("No persistent spawn HAPPY for ${player.name}; using world spawn at ${vanillaRespawn.blockX},${vanillaRespawn.blockY},${vanillaRespawn.blockZ}")
        }
    }
}