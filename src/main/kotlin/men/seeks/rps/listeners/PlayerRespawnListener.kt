package men.seeks.rps.listeners

import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerRespawnEvent
import org.bukkit.event.EventHandler
import men.seeks.rps.spawn.SpawnManager

class PlayerRespawnListener(private val spawnManager: SpawnManager) : Listener {
    @EventHandler
    fun onRespawn(event: PlayerRespawnEvent) {
        val player = event.player
        val spawn = spawnManager.getSpawn(player)
        if (spawn != null) {
            event.respawnLocation = spawn
        }
    }
}