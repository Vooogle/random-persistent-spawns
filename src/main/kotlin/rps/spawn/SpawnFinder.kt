package rps.spawn

import rps.util.Debug
import org.bukkit.Location
import org.bukkit.World
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ThreadLocalRandom
import kotlin.math.ceil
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

        Debug.log("border search: center=$centerX,$centerZ radius=$maxRadius")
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
        val virtualSide = ceil(sqrt(candidateCount.toDouble())).toInt().coerceAtLeast(1)

        val search = Search(
            world = world,
            originX = originX,
            originZ = originZ,
            radius = clamped,
            side = side,
            count = candidateCount,
            coprime = calculateBestStride(candidateCount, virtualSide),
            offset = ThreadLocalRandom.current().nextInt(candidateCount),
            virtualSide = virtualSide,
            ignoreLeaves = ignoreLeaves,
        )
        search.start()
        return search.future
    }

    /**
     * One running search. Holds the walk state so the step function stays readable,
     * and so the finished log line can report how many candidates it burned and how
     * long the whole thing took.
     */
    private class Search(
        val world: World,
        val originX: Int,
        val originZ: Int,
        val radius: Int,
        val side: Int,
        val count: Int,
        val coprime: Int,
        val offset: Int,
        val virtualSide: Int,
        val ignoreLeaves: Boolean,
    ) {
        val future = CompletableFuture<Location?>()

        private val startedAt = System.nanoTime()
        private var tried = 0
        private var chunkErrors = 0

        fun start() {
            Debug.log(
                "spawn search: origin=$originX,$originZ radius=$radius candidates=$count " +
                    "coprime=$coprime virtualSide=$virtualSide",
            )
            step()
        }

        private fun step() {
            if (future.isDone) return
            if (tried >= count) {
                finish(null)
                return
            }
            val value = (offset.toLong() + coprime.toLong() * tried) % count
            tried++

            // map the counter onto the virtual grid
            val virtualX = (value % virtualSide).toInt()
            val virtualZ = (value / virtualSide).toInt()

            // scale those coordinates up to the real search area
            val scale = side.toDouble() / virtualSide.toDouble()
            val targetX = originX + (virtualX * scale).toInt() - radius
            val targetZ = originZ + (virtualZ * scale).toInt() - radius

            world.getChunkAtAsync(targetX shr 4, targetZ shr 4).whenComplete { _, error ->
                if (error != null) {
                    chunkErrors++
                    step()
                    return@whenComplete
                }
                val feetY = runCatching { SafeSpawn.findY(world, targetX, targetZ, ignoreLeaves) }.getOrNull()
                if (feetY != null) {
                    finish(Location(world, targetX + 0.5, feetY.toDouble(), targetZ + 0.5))
                } else {
                    step()
                }
            }
        }

        private fun finish(location: Location?) {
            val millis = (System.nanoTime() - startedAt) / 1_000_000
            val errors = if (chunkErrors > 0) " chunkErrors=$chunkErrors" else ""
            if (location == null) {
                Debug.log("spawn search failed: tried=$tried of $count in ${millis}ms$errors")
            } else {
                Debug.log(
                    "spawn search hit: ${location.blockX},${location.blockY},${location.blockZ} " +
                        "tried=$tried of $count in ${millis}ms$errors",
                )
            }
            future.complete(location)
        }
    }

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
