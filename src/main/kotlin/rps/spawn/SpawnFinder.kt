package rps.spawn

import rps.util.Debug
import org.bukkit.Location
import org.bukkit.World
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ThreadLocalRandom
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Picks a random safe spawn inside a square area, walking the candidates the same way
 * vanilla does. Also fixes MC-302446, where grid scaling pins every candidate to the
 * northern edge of a large search area.
 */
object SpawnFinder {

    /**
     * Finds a safe spawn anywhere inside the world border. Samples is how many cells
     * to try before giving up, buffer is how far to stay clear of the border wall.
     * Gives back a centred location on safe ground, or null when nothing works.
     */
    fun findWithinBorder(world: World, samples: Int, buffer: Int = 192, ignoreLeaves: Boolean = true): CompletableFuture<Location?> {
        val border = world.worldBorder
        val centerX = border.center.blockX
        val centerZ = border.center.blockZ
        
        // half the border size, minus the safety buffer
        val maxRadius = max(1, (border.size / 2.0).toInt() - buffer)
        
        Debug.log("Starting global border spawn search: center=$centerX,$centerZ radius=$maxRadius")
        return find(world, centerX, centerZ, maxRadius, samples, ignoreLeaves)
    }

    /**
     * Searches a square centred on the given block position. Radius is half the width
     * and gets clamped to the world border, samples is how many cells to try. Gives
     * back a centred location on safe ground, or null when nothing works.
     */
    fun find(world: World, originX: Int, originZ: Int, radius: Int, samples: Int, ignoreLeaves: Boolean = true): CompletableFuture<Location?> {
        val clamped = clampToBorder(world, originX, originZ, radius)
        val side = clamped * 2 + 1
        val candidateCount = min(samples.toLong(), side.toLong() * side.toLong()).toInt().coerceAtLeast(1)
        
        // Spread the candidates over a virtual grid, then scale it up to the real
        // area. 1024 candidates gives a 32 by 32 grid. Round up rather than down,
        // because a count that is not square would push candidates outside the area.
        val virtualSide = kotlin.math.ceil(sqrt(candidateCount.toDouble())).toInt().coerceAtLeast(1)
        
        val coprime = calculateBestStride(candidateCount, virtualSide)
        val offset = ThreadLocalRandom.current().nextInt(candidateCount)

        val future = CompletableFuture<Location?>()
        Debug.log("spawn search: origin=$originX,$originZ radius=$clamped candidates=$candidateCount coprime=$coprime virtualSide=$virtualSide")
        tryCandidate(world, originX, originZ, clamped, side, candidateCount, coprime, offset, 0, virtualSide, ignoreLeaves, future)
        return future
    }

    private fun tryCandidate(
        world: World, originX: Int, originZ: Int, radius: Int, side: Int,
        count: Int, coprime: Int, offset: Int, index: Int, virtualSide: Int,
        ignoreLeaves: Boolean, future: CompletableFuture<Location?>,
    ) {
        if (future.isDone) return
        if (index >= count) {
            future.complete(null)
            return
        }
        val value = (offset.toLong() + coprime.toLong() * index) % count
        
        // map the counter onto the virtual grid
        val virtualX = (value % virtualSide).toInt()
        val virtualZ = (value / virtualSide).toInt()
        
        // scale those coordinates up to the real search area
        val scale = side.toDouble() / virtualSide.toDouble()
        val deltaX = (virtualX * scale).toInt()
        val deltaZ = (virtualZ * scale).toInt()
        
        val targetX = originX + deltaX - radius
        val targetZ = originZ + deltaZ - radius

        world.getChunkAtAsync(targetX shr 4, targetZ shr 4).whenComplete { _, err ->
            if (err != null) {
                next(world, originX, originZ, radius, side, count, coprime, offset, index, virtualSide, ignoreLeaves, future)
                return@whenComplete
            }
            val feetY = runCatching { SafeSpawn.findY(world, targetX, targetZ, ignoreLeaves) }.getOrNull()
            if (feetY != null) {
                future.complete(Location(world, targetX + 0.5, feetY.toDouble(), targetZ + 0.5))
            } else {
                next(world, originX, originZ, radius, side, count, coprime, offset, index, virtualSide, ignoreLeaves, future)
            }
        }
    }

    private fun next(
        world: World, originX: Int, originZ: Int, radius: Int, side: Int,
        count: Int, coprime: Int, offset: Int, index: Int, virtualSide: Int,
        ignoreLeaves: Boolean, future: CompletableFuture<Location?>,
    ) = tryCandidate(world, originX, originZ, radius, side, count, coprime, offset, index + 1, virtualSide, ignoreLeaves, future)

    /** Shrinks the radius so the square stays inside the world border. */
    private fun clampToBorder(world: World, originX: Int, originZ: Int, radius: Int): Int {
        val border = world.worldBorder
        val half = border.size / 2.0
        val dx = kotlin.math.abs(originX - border.center.x)
        val dz = kotlin.math.abs(originZ - border.center.z)
        val distToBorder = floor(half - max(dx, dz)).toInt()
        return when {
            distToBorder <= 1 -> 1
            distToBorder < radius -> max(0, distToBorder)
            else -> radius
        }
    }

    // greatest common divisor
    private tailrec fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)

    /**
     * Picks a stride that shares no factors with the candidate count and does not line
     * up with the grid width, which would walk the area in diagonal stripes.
     */
    private fun calculateBestStride(candidateCount: Int, side: Int): Int {
        if (candidateCount <= 16) return max(1, candidateCount - 1)
        
        var stride = 17
        while (true) {
            val isCoprimeToTotal = gcd(stride, candidateCount) == 1
            val doesntAlignWithGrid = side % stride != 0 && stride % side != 0
            
            if (isCoprimeToTotal && doesntAlignWithGrid) {
                return stride
            }
            stride++
        }
    }
}