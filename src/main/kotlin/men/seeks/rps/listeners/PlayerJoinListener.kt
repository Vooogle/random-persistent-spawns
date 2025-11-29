package men.seeks.rps.listeners

import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.EventHandler
import men.seeks.rps.spawn.SpawnManager

class PlayerJoinListener(private val spawnManager: SpawnManager) : Listener {
    @EventHandler
    fun onJoin(event: PlayerJoinEvent) {
        val player = event.player
        if (spawnManager.getSpawn(player) == null) {
            spawnManager.resetSpawn(player)
        }
    }
}