package men.seeks.rps.spawn

import men.seeks.rps.config.ConfigManager
import men.seeks.rps.config.MessageManager
import men.seeks.rps.data.SpawnDatabase
import men.seeks.rps.util.DebugLogger
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType

class SpawnManager(
    private val plugin: JavaPlugin,
    private val config: ConfigManager,
    private val messages: MessageManager,
    private val debug: DebugLogger,
    private val database: SpawnDatabase,
    private val generator: SpawnGenerator
) {

    fun getSpawn(player: Player): Location? {
        return database.getSpawn(player.uniqueId)
    }

    fun setRandomFirstSpawn(player: Player) {
        resetSpawn(player, 0, isFirstJoin = true, heldOnJoin = true)
    }

    fun setSpawn(player: Player, location: Location) {
        database.setSpawn(player.uniqueId, location)

        safeTeleport(player, location)
        updateCompass(player, location)

        debug.logDebug("Set spawn for ${player.name} at ${location.blockX},${location.blockY},${location.blockZ}")
    }

    fun resetSpawn(player: Player, retries: Int = 0, isFirstJoin: Boolean = false, heldOnJoin: Boolean = false) {
        val maxRetries = 5
        val killOnSuccess = !isFirstJoin && !heldOnJoin && config.getKillOnSpawnChange()

        if (retries >= maxRetries) {
            debug.logDebug("Reset failed for ${player.name}: Maximum $maxRetries attempts reached.")
            if (heldOnJoin) releaseHold(player)
            messages.send(player, "error_reset_failed_max_retries")
            return
        }

        val world = player.world
        messages.send(player, "spawn_look")

        generator.generateAsync(world).thenAccept { location ->
            Bukkit.getScheduler().runTask(plugin, Runnable {
                if (!player.isOnline) return@Runnable

                if (location == null) {
                    debug.logDebug("Spawn generation returned null for ${player.name}, retrying...")
                    messages.send(player, "spawn_shift_retry")
                    resetSpawn(player, retries + 1, isFirstJoin, heldOnJoin)
                    return@Runnable
                }

                if (heldOnJoin) {
                    releaseHold(player)
                }

                val messageKey = if (isFirstJoin) "welcome_new_player" else "reset_command"
                messages.send(player, messageKey)

                if (killOnSuccess) {
                    player.damage(player.health + 1000.0)
                    messages.send(player, "reset_sacrifice_death")
                    debug.logDebug("${player.name} has been killed.")

                    Bukkit.getScheduler().runTaskLater(plugin, Runnable {
                        if (!player.isOnline) return@Runnable
                        database.setSpawn(player.uniqueId, location)
                        updateCompass(player, location)
                        debug.logDebug("Spawn saved for ${player.name} post-kill.")
                    }, 1L)
                } else {
                    setSpawn(player, location)
                }
            })
        }
    }

    fun removeSpawn(player: Player) {
        database.removeSpawn(player.uniqueId)
        debug.logDebug("Removed spawn for ${player.name}")
    }

    fun updateCompass(player: Player, location: Location) {
        Bukkit.getScheduler().runTaskLater(plugin, Runnable {
            if (!player.isOnline) return@Runnable
            player.compassTarget = location
            player.setRespawnLocation(location, true)
            debug.logDebug("Compass + respawn location set for ${player.name} at ${location.blockX},${location.blockY},${location.blockZ}")
        }, 2L)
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

        val safeSpawn = generator.ensureSafeAboveHighest(spawn)

        if (!generator.isSpawnSafe(safeSpawn)) {
            messages.send(player, "error_not_safe")
            resetSpawn(player, 0)
            return true
        } else if (safeSpawn.blockY != spawn.blockY) {
            setSpawn(player, safeSpawn)
            debug.logDebug("Adjusted Y coordinate for ${player.name}'s spawn to ${safeSpawn.blockY}")
        }
        return false
    }

    private fun releaseHold(player: Player) {
        player.isInvulnerable = false
        player.removePotionEffect(PotionEffectType.BLINDNESS)
        player.removePotionEffect(PotionEffectType.SLOWNESS)
        player.removePotionEffect(PotionEffectType.JUMP_BOOST)
        debug.logDebug("Released hold on ${player.name}")
    }

    private fun safeTeleport(player: Player, location: Location) {
        player.teleport(location)
        player.fallDistance = 0f
        player.addPotionEffect(PotionEffect(PotionEffectType.RESISTANCE, 100, 255, false, false, false))
        player.addPotionEffect(PotionEffect(PotionEffectType.FIRE_RESISTANCE, 100, 0, false, false, false))
    }
}
