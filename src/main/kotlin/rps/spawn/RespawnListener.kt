package rps.spawn

import rps.Main
import rps.util.Debug
import rps.util.minimessage.MiniMessage
import com.destroystokyo.paper.event.player.PlayerPostRespawnEvent
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerRespawnEvent

/**
 * Sends dead players to their own spawn instead of the world spawn. Beds and anchors
 * win when respect-bed is on, and only deaths are touched, so end portal returns and
 * the like stay vanilla.
 */
class RespawnListener(private val plugin: Main, private val service: SpawnService) : Listener {

    /** Players whose next respawn goes to their own spawn no matter what. */
    private val forceNext = java.util.concurrent.ConcurrentHashMap.newKeySet<java.util.UUID>()

    /** Marks a player so their next respawn ignores the bed and config checks. */
    fun markForceNext(uuid: java.util.UUID) {
        forceNext += uuid
    }

    @EventHandler(priority = EventPriority.HIGH)
    fun onRespawn(event: PlayerRespawnEvent) {
        // Read the flag before checking the reason. A reroll kill forces the respawn
        // itself, which the server reports as a plugin respawn, not a death.
        val forced = forceNext.remove(event.player.uniqueId)
        if (!forced) {
            if (event.respawnReason != PlayerRespawnEvent.RespawnReason.DEATH) return
            if (!plugin.config.getBoolean("respawn.enabled", true)) return
            if (plugin.config.getBoolean("respawn.respect-bed", true) && (event.isBedSpawn || event.isAnchorSpawn)) return
        }

        val stored = service.store.get(event.player.uniqueId)?.toLocation() ?: return
        // repair in place first when we can do it without loading a chunk here
        val spawn = plugin.spawnGuard.repairLoaded(event.player.uniqueId, stored) ?: stored
        event.respawnLocation = spawn
        Debug.log("respawned ${event.player.name} at personal spawn ${spawn.blockX},${spawn.blockY},${spawn.blockZ}")
    }

    /**
     * The spawn may have been built over, flooded or blown up since it was rolled.
     * Repair it after the respawn and move the player onto the fixed spot. They stay
     * in the same area either way.
     */
    @EventHandler
    fun onPostRespawn(event: PlayerPostRespawnEvent) {
        if (!plugin.spawnGuard.enabled()) return
        val player = event.player
        val spawn = service.store.get(player.uniqueId)?.toLocation() ?: return
        val at = player.location
        if (at.world != spawn.world || at.distanceSquared(spawn) > 4.0) return // respawned elsewhere (bed, anchor)

        plugin.spawnGuard.revalidate(player.uniqueId).thenAccept { moved ->
            if (moved == null || !player.isOnline) return@thenAccept
            player.teleportAsync(moved).thenRun {
                MiniMessage.message(player, "spawn-shifted")
                service.applyCompass(player)
            }
        }
    }
}
