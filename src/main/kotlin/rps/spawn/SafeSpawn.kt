package rps.spawn

import org.bukkit.HeightMap
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.Tag
import org.bukkit.World
import org.bukkit.block.Block
import kotlin.math.min

/**
 * Port of the vanilla respawn position search, on the Bukkit API. Given one column it
 * returns the feet height of a safe standing spot, or null.
 *
 * Same steps as vanilla: take the top of the column, reject open water using the
 * surface and ocean floor heightmaps, then scan down for the first solid block with
 * two clear blocks above it.
 *
 * The top uses the no leaves heightmap, the one vanilla uses for spawn placement, so
 * a forest column lands on the ground under the canopy instead of the treetop.
 *
 * Only reads blocks in one column, so it is safe to call from a chunk load callback
 * on both Paper and Folia.
 */
object SafeSpawn {

    /** Blocks we never want a player to spawn on or inside. */
    private val DANGEROUS = setOf(
        Material.LAVA, Material.FIRE, Material.SOUL_FIRE, Material.MAGMA_BLOCK,
        Material.CACTUS, Material.CAMPFIRE, Material.SOUL_CAMPFIRE, Material.SWEET_BERRY_BUSH,
        Material.WITHER_ROSE, Material.POWDER_SNOW, Material.POINTED_DRIPSTONE,
    )

    /** Feet height of a safe spawn in this column, or null when there is none. */
    fun findY(world: World, x: Int, z: Int, ignoreLeaves: Boolean = true): Int? {
        val minY = world.minHeight
        val heightMap = if (ignoreLeaves) HeightMap.MOTION_BLOCKING_NO_LEAVES else HeightMap.MOTION_BLOCKING
        val topY = world.getHighestBlockYAt(x, z, heightMap)
        if (topY < minY) return null

        // vanilla open water rejection
        val surface = world.getHighestBlockYAt(x, z, HeightMap.WORLD_SURFACE)
        val oceanFloor = world.getHighestBlockYAt(x, z, HeightMap.OCEAN_FLOOR)
        if (surface <= topY && surface > oceanFloor) return null

        var y = topY + 1
        while (y >= minY) {
            val block = world.getBlockAt(x, y, z)
            if (block.isLiquid) return null // hit fluid before ground
            if (isSolidGround(block)) {
                val feetY = y + 1
                return if (isSafeSpace(world, x, feetY, z)) feetY else null
            }
            y--
        }
        return null
    }

    /** True when a saved spawn still has solid ground and room to stand. */
    fun isSafe(location: Location): Boolean {
        val world = location.world ?: return false
        val feetY = location.blockY
        if (feetY - 1 < world.minHeight) return false
        val ground = world.getBlockAt(location.blockX, feetY - 1, location.blockZ)
        return isSolidGround(ground) && isSafeSpace(world, location.blockX, feetY, location.blockZ)
    }

    /**
     * The vanilla height fixup for one column. Rise out of whatever buried the spawn,
     * then settle back onto the first ground below, so the spawn stays where it was.
     * Gives up after maxRise blocks and returns null when the column has nothing safe.
     */
    fun fixupY(world: World, x: Int, feetY: Int, z: Int, maxRise: Int): Int? {
        var y = feetY.coerceAtLeast(world.minHeight)
        val ceiling = min(feetY + maxRise, world.maxHeight - 1)

        // up and out of blocks or liquid
        while (y <= ceiling && !isSafeSpace(world, x, y, z)) y++
        if (y > ceiling) return null

        // back down onto ground
        while (y - 1 > world.minHeight && isSafeSpace(world, x, y - 1, z)) y--
        val ground = world.getBlockAt(x, y - 1, z)
        return if (isSolidGround(ground)) y else null
    }

    /** Leaves block movement, but a canopy is not a surface spawn. */
    private fun isSolidGround(block: Block): Boolean {
        val type = block.type
        return type.isSolid && !block.isPassable && type !in DANGEROUS && !Tag.LEAVES.isTagged(type)
    }

    /** Feet and head blocks must be open, dry and not dangerous. */
    private fun isSafeSpace(world: World, x: Int, feetY: Int, z: Int): Boolean {
        if (feetY + 1 > world.maxHeight) return false
        return isClear(world.getBlockAt(x, feetY, z)) && isClear(world.getBlockAt(x, feetY + 1, z))
    }

    private fun isClear(block: Block): Boolean =
        block.isPassable && !block.isLiquid && block.type !in DANGEROUS
}
