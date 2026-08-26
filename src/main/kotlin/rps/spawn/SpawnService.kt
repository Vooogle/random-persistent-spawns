package rps.spawn

import rps.Main
import rps.data.SpawnRecord
import rps.data.SpawnStore
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.entity.Player
import java.util.UUID
import java.util.concurrent.CompletableFuture

/**
 * Joins the config settings to the finder and the store. Everything that needs to
 * give a player a spawn goes through here: the login gate, reroll, invites and the
 * admin commands.
 */
class SpawnService(private val plugin: Main, val store: SpawnStore) {

    private val config get() = plugin.config

    /** The world to search, from config, falling back to the default overworld. */
    fun spawnWorld(): World {
        val name = config.getString("spawn.world").orEmpty()
        return name.takeIf { it.isNotBlank() }?.let { plugin.server.getWorld(it) }
            ?: plugin.server.worlds.first()
    }

    /** Skip tree canopies, the way the vanilla spawn placement heightmap does. */
    private fun ignoreLeaves(): Boolean = config.getBoolean("spawn.ignore-leaves", true)

    /** Find a fresh random spawn using the configured origin, radius and samples. */
    fun findRandom(): CompletableFuture<Location?> {
        val world = spawnWorld()
        val samples = config.getInt("spawn.samples", 1024)
        if (config.getBoolean("spawn.worldborder.enabled", false)) {
            val padding = config.getInt("spawn.worldborder.padding", 192).coerceAtLeast(0)
            return SpawnFinder.findWithinBorder(world, samples, padding, ignoreLeaves())
        }
        val radius = config.getInt("spawn.radius.value", 480)
        return SpawnFinder.find(world, 0, 0, radius, samples, ignoreLeaves())
    }

    /** Finds a safe spawn near a location. Used by invites and by spawn repair. */
    fun findNear(center: Location, radius: Int): CompletableFuture<Location?> {
        val samples = config.getInt("spawn.samples", 1024)
        return SpawnFinder.find(center.world, center.blockX, center.blockZ, radius, samples, ignoreLeaves())
    }

    /** Saves a spawn for one player. */
    fun save(uuid: UUID, location: Location) = store.set(uuid, SpawnRecord.of(location))

    /** Points the compass at their spawn when the compass option is on. */
    fun applyCompass(player: Player) {
        if (!config.getBoolean("compass", true)) return
        store.get(player.uniqueId)?.toLocation()?.let { player.compassTarget = it }
    }

    /**
     * Same thing a tick later. Join, respawn and world change all finish by sending
     * the world spawn to the client, which would overwrite a target set during them.
     */
    fun applyCompassNextTick(player: Player) {
        if (!config.getBoolean("compass", true)) return
        player.scheduler.runDelayed(plugin, { if (player.isOnline) applyCompass(player) }, null, 1L)
    }

}
