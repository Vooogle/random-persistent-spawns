package rps.util

import rps.Main
import org.bukkit.entity.Player

/**
 * Fresh start on a new spawn. Kills the player, then forces the respawn a tick later
 * so they never see the death screen. Because it is a real death the vanilla rules
 * apply, items and xp drop at the old spot and keepInventory is honoured. The
 * respawn listener then puts them on the newly rolled spawn.
 */
object SpawnKill {

    /**
     * Runs the kill when the boolean at [configKey] is on. True when it ran, so the
     * caller should skip its own teleport.
     */
    fun apply(plugin: Main, player: Player, configKey: String): Boolean {
        if (!plugin.config.getBoolean(configKey, true)) return false
        // make sure the respawn lands on the new spawn even when the respawn
        // feature is off or a bed would normally win
        plugin.respawnListener.markForceNext(player.uniqueId)
        player.scheduler.run(plugin, {
            if (!player.isOnline) return@run
            player.health = 0.0
            // next tick, skip the respawn screen
            player.scheduler.runDelayed(plugin, {
                if (player.isOnline && player.isDead) player.spigot().respawn()
                // the respawn sends the world spawn to the client, so the compass
                // only sticks once that has gone out
                plugin.spawnService.applyCompassNextTick(player)
            }, null, 1L)
        }, null)
        return true
    }
}
