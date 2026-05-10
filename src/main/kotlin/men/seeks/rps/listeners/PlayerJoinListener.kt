package men.seeks.rps.listeners

import men.seeks.rps.spawn.SpawnManager
import men.seeks.rps.util.DebugLogger
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType

class PlayerJoinListener(
    private val spawnManager: SpawnManager,
    private val debug: DebugLogger
) : Listener {
    @EventHandler
    fun onJoin(event: PlayerJoinEvent) {
        val player = event.player
        val existing = spawnManager.getSpawn(player)

        if (existing == null) {
            player.isInvulnerable = true
            player.addPotionEffect(PotionEffect(PotionEffectType.BLINDNESS, PotionEffect.INFINITE_DURATION, 255, false, false, false))
            player.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, PotionEffect.INFINITE_DURATION, 255, false, false, false))
            player.addPotionEffect(PotionEffect(PotionEffectType.JUMP_BOOST, PotionEffect.INFINITE_DURATION, 128, false, false, false))

            if (!player.hasPlayedBefore()) {
                debug.logDebug("NEW PLAYER detected: ${player.name}. Holding until spawn is found.")
                spawnManager.setRandomFirstSpawn(player)
            } else {
                debug.logDebug("Spawn data missing for ${player.name}. Holding until spawn is found.")
                spawnManager.resetSpawn(player, heldOnJoin = true)
            }
        } else {
            debug.logDebug("Persistent spawn exists for ${player.name}.")
            spawnManager.updateCompass(player, existing)
        }
    }
}
