package rps.spawn

import rps.Main
import rps.util.Debug
import org.bukkit.Location
import java.util.UUID
import java.util.concurrent.CompletableFuture

/**
 * Keeps a spawn that already exists usable, rather than handing out a new one.
 * Vanilla does the same when a respawn spot is blocked: rise out of the way, settle
 * back onto ground, no new search.
 *
 * Still safe means nothing changes. Buried or flooded is fixed in the same column.
 * If the column is hopeless it searches a short way around the old spawn, so the
 * player keeps their area.
 */
class SpawnGuard(private val plugin: Main, private val service: SpawnService) {

    private val config get() = plugin.config

    fun enabled(): Boolean = config.getBoolean("spawn.revalidate.enabled", true)

    private fun radius() = config.getInt("spawn.revalidate.radius", 16)
    private fun maxRise() = config.getInt("spawn.revalidate.max-rise", 8)

    /**
     * Checks the saved spawn and repairs it if needed, saving any change. Loads the
     * spawn chunk, so call it off the main thread. Gives back the repaired location,
     * or null when the spawn was already fine, missing, or could not be fixed.
     */
    fun revalidate(uuid: UUID): CompletableFuture<Location?> {
        val current = service.store.get(uuid)?.toLocation()
        if (!enabled() || current == null) return CompletableFuture.completedFuture(null)

        val world = current.world
        val future = CompletableFuture<Location?>()
        world.getChunkAtAsync(current.blockX shr 4, current.blockZ shr 4).whenComplete { _, err ->
            if (err != null) {
                future.complete(null)
                return@whenComplete
            }
            if (SafeSpawn.isSafe(current)) {
                future.complete(null)
                return@whenComplete
            }
            val fixed = fixInColumn(current)
            if (fixed != null) {
                service.save(uuid, fixed)
                Debug.log("repaired spawn for $uuid in-column at ${fixed.blockX},${fixed.blockY},${fixed.blockZ}")
                future.complete(fixed)
                return@whenComplete
            }
            // column is unusable, so shift them a little instead of rerolling
            service.findNear(current, radius()).whenComplete { nearby, searchErr ->
                if (searchErr != null || nearby == null) {
                    Debug.log("could not repair spawn for $uuid; keeping the old record")
                    future.complete(null)
                } else {
                    service.save(uuid, nearby)
                    Debug.log("shifted spawn for $uuid to ${nearby.blockX},${nearby.blockY},${nearby.blockZ}")
                    future.complete(nearby)
                }
            }
        }
        return future
    }

    /**
     * Same column repair for the main thread. Only runs when the chunk is loaded
     * already, so nothing stalls waiting on one. Used at respawn so the player never
     * appears inside the blocks that buried their spawn. Null means keep the old one.
     */
    fun repairLoaded(uuid: UUID, location: Location): Location? {
        if (!enabled()) return null
        val world = location.world ?: return null
        if (!world.isChunkLoaded(location.blockX shr 4, location.blockZ shr 4)) return null
        if (SafeSpawn.isSafe(location)) return null
        val fixed = fixInColumn(location) ?: return null
        service.save(uuid, fixed)
        Debug.log("repaired spawn for $uuid at respawn: ${fixed.blockX},${fixed.blockY},${fixed.blockZ}")
        return fixed
    }

    /** Single column repair. The chunk has to be loaded already. */
    private fun fixInColumn(location: Location): Location? {
        val world = location.world ?: return null
        val feetY = SafeSpawn.fixupY(world, location.blockX, location.blockY, location.blockZ, maxRise())
            ?: return null
        return Location(
            world, location.blockX + 0.5, feetY.toDouble(), location.blockZ + 0.5,
            location.yaw, location.pitch,
        )
    }
}
