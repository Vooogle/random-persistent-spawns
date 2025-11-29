package men.seeks.rps.spawn

import org.bukkit.Location
import org.bukkit.World

class SpawnGenerator {
    fun generate(world: World): Location { /* random coords */ }
    fun findSafeLocation(world: World, x: Int, z: Int): Location? { /* safety checks */ }
}