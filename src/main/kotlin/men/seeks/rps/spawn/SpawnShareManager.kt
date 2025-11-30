// src/main/kotlin/men/seeks/rps/spawn/SpawnShareManager.kt
package men.seeks.rps.spawn

import men.seeks.rps.config.ConfigManager
import men.seeks.rps.config.MessageManager
import men.seeks.rps.util.DebugLogger
import men.seeks.rps.util.PermissionUtil
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin
import java.util.*
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ThreadLocalRandom

class SpawnShareManager(
    private val spawnManager: SpawnManager,
    private val config: ConfigManager,
    private val messages: MessageManager,
    private val debug: DebugLogger,
    private val permissions: PermissionUtil
) {
    private val pluginInstance: JavaPlugin = debug.getPluginInstance()

    private val pending: MutableMap<UUID, UUID> = mutableMapOf()
    private val maxRetries = 10
    private val shiftradius = 5

    private fun extractCurrentUsageCount(player: Player): Int {
        return permissions.getPlayerEffectivePermissions(player)
            .map { it.permission }
            .filter { it.startsWith("rps.spawn.shared.amount.") }
            .mapNotNull { node -> node.substringAfterLast('.').toIntOrNull() }
            .maxOrNull() ?: 0
    }

    fun requestShare(from: Player, to: Player): Boolean {
        debug.logDebug("${from.name} is attempting to share spawn with ${to.name}.")

        if (!config.isShareEnabled()) {
            messages.send(from, "error_share_disabled")
            return false
        }

        val used = extractCurrentUsageCount(from)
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

        // Start the recursive, async chunk loading process
        findSafeOffsetAsyncRecursive(base, sharee, sharer, 0)

        return true
    }

    // --- Utility Methods ---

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

    private fun shiftForSafeSpawn(world: World, failedLoc: Location): Location? {
        val baseX = failedLoc.blockX
        val baseZ = failedLoc.blockZ

        for (dx in -shiftradius..shiftradius) {
            for (dz in -shiftradius..shiftradius) {
                if (dx == 0 && dz == 0) continue

                val tempLoc = Location(world, (baseX + dx).toDouble(), 0.0, (baseZ + dz).toDouble())

                // Reuse SpawnManager's public safety methods
                val shiftedLoc = spawnManager.ensureSafeAboveHighest(tempLoc)

                if (spawnManager.isSpawnSafe(shiftedLoc)) {
                    return shiftedLoc
                }
            }
        }
        return null
    }

    private fun findSafeOffsetAsyncRecursive(base: Location, sharee: Player, sharer: Player, retries: Int) {
        if (retries >= maxRetries) {
            debug.logDebug("Failed to find a safe offset after $maxRetries retries. Defaulting to base location.")
            Bukkit.getScheduler().runTask(pluginInstance, Runnable {
                val near = spawnManager.ensureSafeAboveHighest(base)
                finalizeShare(sharee, sharer, near)
            })
            return
        }

        CompletableFuture.supplyAsync {
            return@supplyAsync calculateOffsetXZ(base, config.getShareRadius())
        }.thenAccept { offsetLoc ->
            val chunkX = offsetLoc.blockX shr 4
            val chunkZ = offsetLoc.blockZ shr 4
            val futureChunk = base.world.getChunkAtAsync(chunkX, chunkZ, true)

            futureChunk.thenAccept { _ ->
                Bukkit.getScheduler().runTask(pluginInstance, Runnable {
                    val safeLoc = spawnManager.ensureSafeAboveHighest(offsetLoc)

                    // 🎯 SUCCESS PATH 1: Initial location is safe
                    if (spawnManager.isSpawnSafe(safeLoc)) {
                        debug.logDebug("Found safe offset at ${safeLoc.toBlockLocation()} after ${retries} attempts.")
                        finalizeShare(sharee, sharer, safeLoc)
                        return@Runnable
                    }

                    // --- SHIFTING LOGIC ---
                    debug.logDebug("Offset location was unsafe. Attempting local shift...")
                    val shiftedLoc = shiftForSafeSpawn(base.world, safeLoc)

                    // 🎯 SUCCESS PATH 2: Shifted location is safe
                    if (shiftedLoc != null) {
                        debug.logDebug("Found safe offset via shift at ${shiftedLoc.toBlockLocation()}.")
                        finalizeShare(sharee, sharer, shiftedLoc)
                        return@Runnable
                    }

                    // --- FAILURE PATH: Retry ---
                    debug.logDebug("Local shift failed. Triggering full asynchronous retry (Attempt ${retries + 2}).")
                    findSafeOffsetAsyncRecursive(base, sharee, sharer, retries + 1)
                })
            }.exceptionally { ex ->
                debug.logDebug("Chunk load failed for offset (Attempt ${retries + 1}): ${ex.message}")
                findSafeOffsetAsyncRecursive(base, sharee, sharer, retries + 1)
                null
            }
        }
    }

    /**
     * Finalizes the spawn share process, storing the new usage count in the permissions system.
     * MUST be called on the Main Thread. Kills the SHAREE conditionally.
     */
    private fun finalizeShare(sharee: Player, sharer: Player, finalLoc: Location) {
        // --- 1. Update Usage Count in Permissions ---
        val previousUsed = extractCurrentUsageCount(sharer)
        val newUsed = previousUsed + 1

        val permPrefix = "rps.spawn.shared.amount."

        if (previousUsed > 0) {
            val oldPerm = permPrefix + previousUsed
            permissions.removePermission(sharer, oldPerm)
        }

        val newPerm = permPrefix + newUsed
        permissions.setPermission(sharer, newPerm, true)

        // --- 2. Set Spawn and Send Messages ---
        pending.remove(sharee.uniqueId)

        // Set new spawn for the sharee AND teleport them
        spawnManager.setSpawn(sharee, finalLoc)

        // Send final messages
        messages.send(sharer, "share_accepted", mapOf("sharee" to sharee.name))
        messages.send(sharee, "share_accept", mapOf("sharer" to sharer.name))
        debug.logDebug("${sharee.name} accepted share from ${sharer.name} at ${finalLoc.toBlockLocation()}. Shares used: $newUsed")

        // --- 3. KILL THE SHAREE (Conditional) ---
        if (config.getKillOnSpawnChange()) {
            val currentHealth = sharee.health
            sharee.damage(currentHealth + 1000.0) // Kill instantly
            messages.send(sharee, "share_accept_death")
            debug.logDebug("${sharee.name} has been killed after accepting the spawn share.")
        }
    }


    private fun DebugLogger.getPluginInstance(): JavaPlugin {
        return this.plugin
    }
}