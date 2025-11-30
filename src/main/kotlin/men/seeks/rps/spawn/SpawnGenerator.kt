// src/main/kotlin/men/seeks/rps/spawn/SpawnGenerator.kt
package men.seeks.rps.spawn

import men.seeks.rps.config.ConfigManager
import men.seeks.rps.util.DebugLogger
import org.bukkit.Location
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
        val radius = config.getSpawnAmount() // Using getSpawnAmount for the large radius
        val rand = ThreadLocalRandom.current()
        val worldBorder = world.worldBorder

        val centerX = worldBorder.center.x.toInt()
        val centerZ = worldBorder.center.z.toInt()

        val r = radius.coerceAtMost((worldBorder.size / 2.0).toInt())

        val dx = rand.nextInt(-r, r + 1)
        val dz = rand.nextInt(-r, r + 1)

        val finalX = centerX + dx
        val finalZ = centerZ + dz

        debug.logDebug("Generated random XZ: ($finalX, $finalZ) for world ${world.name}")

        // Return a location with 0.0 Y, as the Y coordinate will be fixed by ensureSafeAboveHighest later
        return Location(world, finalX + 0.5, 0.0, finalZ + 0.5)
    }
}