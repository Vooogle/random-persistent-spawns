package men.seeks.rps.spawn

import men.seeks.rps.config.ConfigManager
import men.seeks.rps.util.DebugLogger
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.plugin.java.JavaPlugin
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ThreadLocalRandom

class SpawnGenerator(
    private val plugin: JavaPlugin,
    private val config: ConfigManager,
    private val debug: DebugLogger
) {
    private val unsafeGround = setOf(
        Material.LAVA, Material.FIRE, Material.MAGMA_BLOCK,
        Material.CACTUS, Material.POWDER_SNOW, Material.WATER
    )

    private val passable = setOf(
        Material.AIR, Material.CAVE_AIR, Material.VOID_AIR,
        Material.VINE, Material.TALL_GRASS, Material.SHORT_GRASS,
        Material.SEAGRASS, Material.FERN, Material.LARGE_FERN
    )

    fun generateAsync(world: World, maxAttempts: Int = 20): CompletableFuture<Location?> {
        return attemptGenerate(world, 0, maxAttempts)
    }

    private fun attemptGenerate(world: World, attempt: Int, maxAttempts: Int): CompletableFuture<Location?> {
        if (attempt >= maxAttempts) {
            debug.logDebug("Spawn generation failed after $maxAttempts attempts.")
            return CompletableFuture.completedFuture(null)
        }

        val radius = config.getSpawnAmount()
        val rand = ThreadLocalRandom.current()
        val worldBorder = world.worldBorder
        val centerX = worldBorder.center.x.toInt()
        val centerZ = worldBorder.center.z.toInt()
        val r = radius.coerceAtMost((worldBorder.size / 2.0).toInt())

        val finalX = centerX + rand.nextInt(-r, r + 1)
        val finalZ = centerZ + rand.nextInt(-r, r + 1)

        val chunkX = finalX shr 4
        val chunkZ = finalZ shr 4

        return world.getChunkAtAsync(chunkX, chunkZ, true).thenCompose { _ ->
            val future = CompletableFuture<Location?>()

            Bukkit.getScheduler().runTask(plugin, Runnable {
                val loc = findSafeY(world, finalX, finalZ)
                if (loc != null) {
                    val biome = world.getBiome(loc.blockX, loc.blockY, loc.blockZ).key().toString().lowercase()
                    val whitelist = config.getBiomeWhitelist()
                    val blacklist = config.getBiomeBlacklist()
                    val biomeAllowed = (whitelist.isEmpty() || whitelist.contains(biome)) && !blacklist.contains(biome)

                    if (biomeAllowed) {
                        debug.logDebug("Spawn found at (${loc.blockX}, ${loc.blockY}, ${loc.blockZ}) biome=$biome attempt=${attempt + 1}")
                        future.complete(loc)
                        return@Runnable
                    }
                    debug.logDebug("Biome $biome rejected at ($finalX, $finalZ), retrying...")
                } else {
                    debug.logDebug("No safe Y at ($finalX, $finalZ), retrying...")
                }

                attemptGenerate(world, attempt + 1, maxAttempts).thenAccept { result ->
                    future.complete(result)
                }
            })

            future
        }
    }

    private fun findSafeY(world: World, x: Int, z: Int): Location? {
        val highestY = world.getHighestBlockYAt(x, z)
        val minY = config.getMinY()

        if (highestY < minY) return null

        val groundY = highestY
        val ground = world.getBlockAt(x, groundY, z)

        if (ground.type.isSolid && ground.type !in unsafeGround) {
            val feetY = groundY + 1
            val feet = world.getBlockAt(x, feetY, z)
            val head = world.getBlockAt(x, feetY + 1, z)

            if (isPassable(feet.type) && isPassable(head.type)) {
                return Location(world, x + 0.5, feetY.toDouble(), z + 0.5)
            }
        }

        for (y in highestY downTo minY) {
            val g = world.getBlockAt(x, y, z)
            if (!g.type.isSolid || g.type in unsafeGround) continue

            val feetY = y + 1
            val f = world.getBlockAt(x, feetY, z)
            val h = world.getBlockAt(x, feetY + 1, z)

            if (isPassable(f.type) && isPassable(h.type)) {
                return Location(world, x + 0.5, feetY.toDouble(), z + 0.5)
            }
        }

        return null
    }

    private fun isPassable(type: Material): Boolean {
        return type.isAir || type in passable
    }

    fun findSafeNearby(world: World, baseX: Int, baseZ: Int, radius: Int = 5): Location? {
        for (dx in -radius..radius) {
            for (dz in -radius..radius) {
                if (dx == 0 && dz == 0) continue
                val loc = findSafeY(world, baseX + dx, baseZ + dz)
                if (loc != null) return loc
            }
        }
        return null
    }

    fun ensureSafeAboveHighest(loc: Location): Location {
        val world = loc.world ?: return loc
        return findSafeY(world, loc.blockX, loc.blockZ) ?: loc
    }

    fun isSpawnSafe(loc: Location): Boolean {
        val world = loc.world ?: return false
        val x = loc.blockX
        val y = loc.blockY
        val z = loc.blockZ

        val feet = world.getBlockAt(x, y, z)
        val head = world.getBlockAt(x, y + 1, z)
        val ground = world.getBlockAt(x, y - 1, z)

        return ground.type.isSolid
                && ground.type !in unsafeGround
                && isPassable(feet.type)
                && isPassable(head.type)
    }
}
