package men.seeks.rps.spawn

import men.seeks.rps.config.ConfigManager
import men.seeks.rps.config.MessageManager
import men.seeks.rps.data.SpawnDatabase
import men.seeks.rps.util.DebugLogger
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ThreadLocalRandom

class SpawnShareManager(
    private val plugin: JavaPlugin,
    private val spawnManager: SpawnManager,
    private val generator: SpawnGenerator,
    private val config: ConfigManager,
    private val messages: MessageManager,
    private val debug: DebugLogger,
    private val database: SpawnDatabase
) {
    private val pending: MutableMap<UUID, UUID> = mutableMapOf()
    private val maxRetries = 10

    fun requestShare(from: Player, to: Player): Boolean {
        debug.logDebug("${from.name} is attempting to share spawn with ${to.name}.")

        if (!config.isShareEnabled()) {
            messages.send(from, "error_share_disabled")
            return false
        }

        val used = database.getShareCount(from.uniqueId)
        val maxLimit = config.getShareMax()

        if (used >= maxLimit) {
            messages.send(from, "error_share_limit")
            return false
        }

        if (from == to) {
            messages.send(from, "error_self_share")
            return false
        }

        pending[to.uniqueId] = from.uniqueId

        messages.send(from, "share_invited", mapOf("sharee" to to.name))
        messages.send(to, "share_invite", mapOf("sharer" to from.name))

        debug.logDebug("Share request from ${from.name} to ${to.name} successfully issued.")
        return true
    }

    fun acceptShare(sharee: Player, sharer: Player): Boolean {
        val expected = pending[sharee.uniqueId]
        if (expected == null || expected != sharer.uniqueId) return false

        val base = spawnManager.getSpawn(sharer) ?: return false

        findSafeOffsetAsync(base, sharee, sharer, 0)
        return true
    }

    private fun calculateOffsetXZ(base: Location, radius: Int): Location {
        val rand = ThreadLocalRandom.current()
        val world = base.world
        val worldBorder = world.worldBorder
        val borderRadius = worldBorder.size / 2.0
        val r = radius.toDouble().coerceAtMost(borderRadius).toInt()

        val dx = rand.nextInt(-r, r + 1)
        val dz = rand.nextInt(-r, r + 1)
        val rawX = base.blockX + dx
        val rawZ = base.blockZ + dz

        val finalX = rawX.toDouble().coerceIn(
            worldBorder.center.x - borderRadius,
            worldBorder.center.x + borderRadius
        ).toInt()

        val finalZ = rawZ.toDouble().coerceIn(
            worldBorder.center.z - borderRadius,
            worldBorder.center.z + borderRadius
        ).toInt()

        return Location(world, finalX + 0.5, 0.0, finalZ + 0.5)
    }

    private fun findSafeOffsetAsync(base: Location, sharee: Player, sharer: Player, retries: Int) {
        if (retries >= maxRetries) {
            debug.logDebug("Failed to find a safe offset after $maxRetries retries. Defaulting to base location.")
            Bukkit.getScheduler().runTask(plugin, Runnable {
                val near = generator.ensureSafeAboveHighest(base)
                finalizeShare(sharee, sharer, near)
            })
            return
        }

        val offsetLoc = calculateOffsetXZ(base, config.getShareRadius())
        val chunkX = offsetLoc.blockX shr 4
        val chunkZ = offsetLoc.blockZ shr 4

        base.world.getChunkAtAsync(chunkX, chunkZ, true).thenAccept { _ ->
            Bukkit.getScheduler().runTask(plugin, Runnable {
                val safeLoc = generator.ensureSafeAboveHighest(offsetLoc)

                if (generator.isSpawnSafe(safeLoc)) {
                    debug.logDebug("Found safe offset at ${safeLoc.toBlockLocation()} after $retries attempts.")
                    finalizeShare(sharee, sharer, safeLoc)
                    return@Runnable
                }

                val shifted = generator.findSafeNearby(base.world, safeLoc.blockX, safeLoc.blockZ)
                if (shifted != null) {
                    debug.logDebug("Found safe offset via shift at ${shifted.toBlockLocation()}.")
                    finalizeShare(sharee, sharer, shifted)
                    return@Runnable
                }

                debug.logDebug("Local shift failed. Retrying (attempt ${retries + 2}).")
                findSafeOffsetAsync(base, sharee, sharer, retries + 1)
            })
        }.exceptionally { ex ->
            debug.logDebug("Chunk load failed for offset (attempt ${retries + 1}): ${ex.message}")
            findSafeOffsetAsync(base, sharee, sharer, retries + 1)
            null
        }
    }

    private fun finalizeShare(sharee: Player, sharer: Player, finalLoc: Location) {
        database.incrementShareCount(sharer.uniqueId)
        pending.remove(sharee.uniqueId)

        spawnManager.setSpawn(sharee, finalLoc)

        messages.send(sharer, "share_accepted", mapOf("sharee" to sharee.name))
        messages.send(sharee, "share_accept", mapOf("sharer" to sharer.name))

        val newCount = database.getShareCount(sharer.uniqueId)
        debug.logDebug("${sharee.name} accepted share from ${sharer.name} at ${finalLoc.toBlockLocation()}. Shares used: $newCount")

        if (config.getKillOnSpawnChange()) {
            sharee.damage(sharee.health + 1000.0)
            messages.send(sharee, "share_accept_death")
            debug.logDebug("${sharee.name} has been killed after accepting the spawn share.")
        }
    }
}
