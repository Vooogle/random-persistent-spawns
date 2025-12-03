// src/main/kotlin/men/seeks/rps/spawn/SpawnGenerator.kt
package men.seeks.rps.spawn

import men.seeks.rps.config.ConfigManager
import men.seeks.rps.util.DebugLogger
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.World
import java.util.concurrent.ThreadLocalRandom

class SpawnGenerator(
    private val config: ConfigManager,
    private val debug: DebugLogger
) {
    /**
     * Generates a random X/Z coordinate within the configured spawn area radius.
     * This must be a NON-BLOCKING operation.
     */
    fun generateSafeXZ(world: World): Location {
        val radius = config.getSpawnAmount()
        val rand = ThreadLocalRandom.current()
        val worldBorder = world.worldBorder

        val centerX = worldBorder.center.x.toInt()
        val centerZ = worldBorder.center.z.toInt()
        val r = radius.coerceAtMost((worldBorder.size / 2.0).toInt())

        val minY = config.getMinY()
        val maxY = config.getMaxY()
        val whitelist = config.getBiomeWhitelist()
        val blacklist = config.getBiomeBlacklist()

        while (true) { // keep going until we find a valid spawn
            val dx = rand.nextInt(-r, r + 1)
            val dz = rand.nextInt(-r, r + 1)
            val finalX = centerX + dx
            val finalZ = centerZ + dz

            // Raycast downward within configured bounds
            for (y in maxY downTo minY + 2) {
                val ground = world.getBlockAt(finalX, y - 1, finalZ)
                val above1 = world.getBlockAt(finalX, y, finalZ)
                val above2 = world.getBlockAt(finalX, y + 1, finalZ)

                val biome = world.getBiome(finalX, y, finalZ).key().toString().lowercase()
                val biomeAllowed = (whitelist.isEmpty() || whitelist.contains(biome)) && !blacklist.contains(biome)

                if (ground.type == Material.GRASS_BLOCK &&
                    !above1.type.isSolid &&
                    !above2.type.isSolid &&
                    biomeAllowed
                ) {
                    debug.logDebug("Spawn found: ($finalX, $finalZ, $y) biome=$biome in world ${world.name}")
                    return Location(world, finalX + 0.5, y.toDouble(), finalZ + 0.5)
                }
            }
            // If no valid Y found for this X/Z, loop again with new random coords
        }
    }
}