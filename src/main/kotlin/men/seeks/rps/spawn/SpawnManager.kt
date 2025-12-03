// src/main/kotlin/men/seeks/rps/spawn/SpawnManager.kt
package men.seeks.rps.spawn

import men.seeks.rps.config.ConfigManager
import men.seeks.rps.config.MessageManager
import men.seeks.rps.util.DebugLogger
import men.seeks.rps.util.PermissionUtil
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin
import java.util.concurrent.CompletableFuture

class SpawnManager(
    private val plugin: JavaPlugin,
    private val config: ConfigManager,
    private val messages: MessageManager,
    private val debug: DebugLogger,
    private val permissions: PermissionUtil,
    private val generator: SpawnGenerator // Injected generator
) {
    private val shiftradius = 5

    fun getSpawn(player: Player): Location? {
        val node = getPlayerSpawnPermissionNode(player) ?: return null
        return parseLocationNode(node)
    }

    fun setRandomFirstSpawn(player: Player) {
        // New players are not killed on first join
        resetSpawn(player, 0, isFirstJoin = true)
    }

    /**
     * Sets a player's spawn location, handling permission removal and setting.
     * Also teleports the player. Must be run SYNCHRONOUSLY.
     */
    fun setSpawn(player: Player, location: Location) {
        // 1. Remove old spawn permissions
        player.effectivePermissions
            .map { it.permission }
            .filter { it.startsWith("rps.spawn.location.") }
            .forEach { permissions.removePermission(player, it) }

        // 2. Set new spawn permission
        val locString = "${location.blockX}.${location.blockY}.${location.blockZ}.${location.world?.name}"
        val node = "rps.spawn.location.$locString"
        val success = permissions.setPermission(player, node, true)

        // 3. Teleport the player
        player.teleport(location)

        debug.logDebug("Set spawn for ${player.name}: $node (success=$success) and teleported.")
    }

    /**
     * Helper function to schedule the execution of setSpawn(player, location) after a delay.
     * Used to implement the Kill -> 1 Tick Delay -> Set Spawn sequence.
     */
    private fun setSpawnLater(player: Player, location: Location, delay: Long) {
        Bukkit.getScheduler().runTaskLater(plugin, Runnable {
            if (player.isOnline) {
                setSpawn(player, location) // Executes the original setSpawn
            } else {
                debug.logDebug("Player ${player.name} logged off during the kill/setSpawn delay.")
            }
        }, delay)
    }

    /**
     * Resets a player's spawn location using an ASYNCHRONOUS CHUNK REQUEST.
     * @param retries The current number of times we've attempted this reset.
     * @param isFirstJoin If true, sends the 'welcome_new_player' message and skips the kill.
     */
    fun resetSpawn(player: Player, retries: Int = 0, isFirstJoin: Boolean = false) {
        val maxRetries = 5

        // Kill if they ran the command AND the config allows it
        val killOnSuccess = !isFirstJoin && config.getKillOnSpawnChange()

        if (retries >= maxRetries) {
            debug.logDebug("Reset failed for ${player.name}: Maximum $maxRetries attempts reached.")
            messages.send(player, "error_reset_failed_max_retries")
            return
        }

        val world = player.world

        // --- Send 'spawn_look' message (synchronous) ---
        messages.send(player, "spawn_look")
        // --------------------------------------------------

        // --- 1. ASYNC: Calculate non-blocking coordinates ---
        CompletableFuture.runAsync {
            debug.logDebug("ASYNC: Starting spawn reset process for ${player.name} (Attempt ${retries + 1}/${maxRetries}, FirstJoin=$isFirstJoin)")

            val newSpawnCandidate: Location
            try {
                newSpawnCandidate = generator.generateSafeXZ(world)
            } catch (e: Exception) {
                messages.send(player, "error_reset_failed")
                return@runAsync
            }

            // --- 2. NON-BLOCKING LOAD: Request the chunk ---
            val chunkX = newSpawnCandidate.blockX shr 4
            val chunkZ = newSpawnCandidate.blockZ shr 4
            val futureChunk = world.getChunkAtAsync(chunkX, chunkZ, true)

            // --- 3. SYNC CALLBACK: Execute safety checks and final actions ---
            futureChunk.thenAccept { chunk ->
                Bukkit.getScheduler().runTask(plugin, Runnable {
                    val initialTempLoc = Location(world, newSpawnCandidate.blockX.toDouble(), 0.0, newSpawnCandidate.blockZ.toDouble())
                    val initialCorrectedLoc = ensureSafeAboveHighest(initialTempLoc)

                    // 🎯 SUCCESS PATH 1: Initial location is safe
                    if (isSpawnSafe(initialCorrectedLoc)) {
                        finalizeReset(player, initialCorrectedLoc, isFirstJoin, killOnSuccess)
                        return@Runnable
                    }

                    // --- SHIFTING LOGIC: Try a radius around the failed coordinate ---
                    debug.logDebug("SYNC: Initial location failed safety check. Attempting local shift...")
                    val shiftedLoc = shiftForSafeSpawn(world, initialCorrectedLoc)

                    // 🎯 SUCCESS PATH 2: Shifted location is safe
                    if (shiftedLoc != null) {
                        debug.logDebug("SYNC: Found safe spawn via shift at ${shiftedLoc.toBlockLocation()}.")
                        finalizeReset(player, shiftedLoc, isFirstJoin, killOnSuccess)
                        return@Runnable
                    }

                    // --- FAILURE PATH: Shift failed, trigger full async retry ---
                    debug.logDebug("SYNC: Local shift failed. Triggering full asynchronous retry (Attempt ${retries + 2}).")

                    messages.send(player, "spawn_shift_retry")
                    resetSpawn(player, retries + 1, isFirstJoin)
                    return@Runnable
                })
            }
                // 5. ASYNC Error Handling:
                .exceptionally { ex ->
                    Bukkit.getScheduler().runTask(plugin, Runnable {
                        messages.send(player, "error_chunk_generation_failed")
                        debug.logDebug("Chunk generation failed for ${player.name}: ${ex.message}")
                    })
                    null
                }
        }
    }

    /**
     * Finalizes a successful spawn reset or first join and handles the kill logic.
     * MODIFIED: Now executes kill first, then schedules setSpawn for 1 tick later.
     * MUST be run SYNCHRONOUSLY.
     */
    private fun finalizeReset(player: Player, finalLoc: Location, isFirstJoin: Boolean, killPlayer: Boolean) {
        // 1. Send appropriate message
        val messageKey = if (isFirstJoin) "welcome_new_player" else "reset_command"
        messages.send(player, messageKey)

        debug.logDebug("SYNC: Preparing finalization for ${player.name}. Kill=${killPlayer}")

        // 2. Execute Kill Logic if required
        if (killPlayer) {
            // A. Execute Kill IMMEDIATELY (Items drop at player's current/old location)
            val currentHealth = player.health
            player.damage(currentHealth + 1000.0) // Kill instantly
            messages.send(player, "reset_sacrifice_death")
            debug.logDebug("${player.name} has been killed.")

            // B. Schedule setSpawn (which includes teleport) for the NEXT tick (1L)
            // This sets the new persistent spawn and teleports the dead player to the new location
            // when they click respawn (or if another plugin auto-respawns them).
            setSpawnLater(player, finalLoc, 1L)
            debug.logDebug("Scheduled setSpawn to occur 1 tick after the kill.")

        } else {
            // If not killing (first join), execute setSpawn immediately (which includes teleport)
            setSpawn(player, finalLoc)
            debug.logDebug("SYNC: Completed spawn set for ${player.name}. New spawn at ${finalLoc.toBlockLocation()}")
        }
    }

    // --- Core Safety and Utility Methods ---

    private fun shiftForSafeSpawn(world: World, failedLoc: Location): Location? {
        val baseX = failedLoc.blockX
        val baseZ = failedLoc.blockZ

        for (dx in -shiftradius..shiftradius) {
            for (dz in -shiftradius..shiftradius) {
                if (dx == 0 && dz == 0) continue

                val tempLoc = Location(world, (baseX + dx).toDouble(), 0.0, (baseZ + dz).toDouble())
                val shiftedLoc = ensureSafeAboveHighest(tempLoc)

                if (isSpawnSafe(shiftedLoc)) {
                    return shiftedLoc
                }
            }
        }
        return null
    }

    fun getPlayerSpawnPermissionNode(player: Player): String? {
        return permissions.getPlayerEffectivePermissions(player)
            .map { it.permission }
            .firstOrNull { it.startsWith("rps.spawn.location.") }
    }

    private fun isSolidAndSafe(material: Material): Boolean {
        val unsafe = setOf(Material.LAVA, Material.FIRE, Material.MAGMA_BLOCK, Material.CACTUS, Material.POWDER_SNOW, Material.WATER)
        return material.isSolid && material !in unsafe
    }

    fun isSpawnSafe(loc: Location): Boolean {
        if (!Bukkit.isPrimaryThread()) {
            debug.logDebug("isSpawnSafe called off-main thread! Must run synchronously.")
            return false
        }
        val world = loc.world ?: return false
        val x = loc.blockX
        val y = loc.blockY
        val z = loc.blockZ

        val feet = world.getBlockAt(x, y, z)
        val head = world.getBlockAt(x, y + 1, z)
        val ground = world.getBlockAt(x, y - 1, z)

        val unsafeGround = setOf(Material.LAVA, Material.FIRE, Material.MAGMA_BLOCK, Material.CACTUS, Material.POWDER_SNOW, Material.WATER)
        val groundIsSolidAndSafe = ground.type.isSolid && ground.type !in unsafeGround

        val safePassableMaterials = setOf(Material.AIR, Material.CAVE_AIR, Material.VOID_AIR, Material.VINE, Material.TALL_GRASS, Material.SEAGRASS)

        val feetIsPassable = feet.type.isAir || feet.type in safePassableMaterials
        val headIsPassable = head.type.isAir || head.type in safePassableMaterials

        return groundIsSolidAndSafe && feetIsPassable && headIsPassable
    }

    fun ensureSafeAboveHighest(loc: Location): Location {
        if (!Bukkit.isPrimaryThread()) {
            debug.logDebug("ensureSafeAboveHighest called off-main thread! Returning original location.")
            return loc
        }

        val world = loc.world ?: return loc
        val x = loc.blockX
        val z = loc.blockZ

        var highestY = world.getHighestBlockYAt(x, z)
        var groundY = -1
        val maxSearchDepth = 30
        var attempts = 0

        while (attempts < maxSearchDepth && highestY > config.getMinY()) {
            val blockBelow = world.getBlockAt(x, highestY - 1, z)

            if (isSolidAndSafe(blockBelow.type)) {
                groundY = highestY - 1
                break
            }
            highestY--
            attempts++
        }

        if (groundY == -1) {
            debug.logDebug("Failed to find solid ground block at $x,$z within search depth.")
            val clampedY = highestY.coerceIn(config.getMinY(), config.getMaxY())
            return Location(world, x + 0.5, (clampedY + 1).toDouble(), z + 0.5, loc.yaw, loc.pitch)
        }

        val spawnY = (groundY + 1).coerceIn(config.getMinY() + 1, config.getMaxY())

        return Location(world, x + 0.5, spawnY.toDouble(), z + 0.5, loc.yaw, loc.pitch)
    }

    fun rerollIfUnsafe(player: Player): Boolean {
        val spawn = getSpawn(player) ?: return false

        val chunk = spawn.chunk
        if (!chunk.isLoaded) {
            debug.logDebug("Spawn chunk at ${chunk.x},${chunk.z} is unloaded. Triggering async reset.")
            messages.send(player, "error_chunk_unloaded")
            resetSpawn(player, 0)
            return true
        }

        val safeSpawn = ensureSafeAboveHighest(spawn)

        if (!isSpawnSafe(safeSpawn)) {
            messages.send(player, "error_not_safe")
            resetSpawn(player, 0)
            return true
        } else if (safeSpawn.blockY != spawn.blockY) {
            setSpawn(player, safeSpawn)
            debug.logDebug("Adjusted Y coordinate for ${player.name}'s spawn to ${safeSpawn.blockY}")
        }
        return false
    }

    private fun parseLocationNode(node: String): Location? {
        val parts = node.split(".")
        if (parts.size < 7) {
            debug.logDebug("Failed to parse spawn node: $node (too few parts)")
            return null
        }

        val x = parts[3].toDoubleOrNull()
        val y = parts[4].toDoubleOrNull()
        val z = parts[5].toDoubleOrNull()
        val worldName = parts[6]

        if (x == null || y == null || z == null) {
            debug.logDebug("Failed to parse coordinates in node: $node")
            return null
        }

        val world: World = plugin.server.getWorld(worldName) ?: run {
            debug.logDebug("World '$worldName' not found for spawn node.")
            return null
        }

        return Location(world, x, y, z)
    }
}