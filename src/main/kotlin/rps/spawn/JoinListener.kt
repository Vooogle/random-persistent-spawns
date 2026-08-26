package rps.spawn

import rps.Main
import rps.util.Debug
import com.destroystokyo.paper.event.player.PlayerPostRespawnEvent
import io.papermc.paper.event.player.AsyncPlayerSpawnLocationEvent
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerJoinEvent

/**
 * Holds a player in the login phase until they have a safe spawn. This event runs on
 * an async thread and the server waits for every handler, so a first time player is
 * never let into the world before their spawn is picked and loaded.
 */
class JoinListener(private val plugin: Main, private val service: SpawnService) : Listener {

    @EventHandler
    fun onSpawnLocation(event: AsyncPlayerSpawnLocationEvent) {
        val uuid = event.connection.profile.id ?: return

        // Returning player: leave them where they logged out, never pull them back
        // to spawn. Their saved spawn is still checked and repaired if the world
        // changed under it, so a later death does not drop them into a wall.
        if (service.store.has(uuid)) {
            runCatching { plugin.spawnGuard.revalidate(uuid).join() }
                .onFailure { plugin.logger.warning("spawn revalidation failed for $uuid: ${it.message}") }
            return
        }

        // No spawn yet. Find and save one now. This thread is async, so blocking
        // here just keeps the player on the joining screen until it is ready.
        val location = try {
            service.findRandom().join()
        } catch (e: Exception) {
            plugin.logger.warning("spawn search failed for $uuid: ${e.message}")
            null
        }
        if (location == null) {
            plugin.logger.warning("no safe spawn found for $uuid; falling back to world spawn")
            return
        }
        service.save(uuid, location)

        // Only first time players get moved. Someone who predates the plugin keeps
        // their position and just gets a spawn recorded, so the rest still works.
        if (event.isNewPlayer) {
            event.setSpawnLocation(location)
            Debug.log("placed new player $uuid at spawn ${location.blockX},${location.blockY},${location.blockZ}")
        } else {
            Debug.log("recorded spawn for existing player $uuid without moving them")
        }
    }

    // The server resets the compass target on join, respawn and world change, so
    // set it again after each of those.
    @EventHandler
    fun onJoin(event: PlayerJoinEvent) {
        service.applyCompassNextTick(event.player)
    }

    @EventHandler
    fun onPostRespawn(event: PlayerPostRespawnEvent) {
        service.applyCompassNextTick(event.player)
    }

    @EventHandler
    fun onChangedWorld(event: PlayerChangedWorldEvent) {
        service.applyCompassNextTick(event.player)
    }
}
