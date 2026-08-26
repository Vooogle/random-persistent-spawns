package rps.spawn

import rps.Main
import rps.util.Durations
import rps.util.minimessage.MiniMessage
import io.papermc.paper.threadedregions.scheduler.ScheduledTask
import net.kyori.adventure.key.Key
import net.kyori.adventure.sound.Sound as AdventureSound
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import org.bukkit.Location
import org.bukkit.Particle
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerQuitEvent
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Handles the self teleport, which is off by default. Plays particles and a sound
 * through the warmup, cancels on damage or movement depending on config, then sends
 * the player to their own spawn.
 */
class TeleportManager(private val plugin: Main, private val service: SpawnService) : Listener {

    private class Warmup(val task: ScheduledTask, val origin: Location)

    private val active = ConcurrentHashMap<UUID, Warmup>()
    private val config get() = plugin.config

    fun start(player: Player) {
        if (!config.getBoolean("spawn-teleport.enabled", false)) {
            MiniMessage.message(player, "teleport-disabled")
            return
        }
        val target = service.store.get(player.uniqueId)?.toLocation()
        if (target == null) {
            MiniMessage.message(player, "spawn-no-personal")
            return
        }
        if (active.containsKey(player.uniqueId)) {
            MiniMessage.message(player, "teleport-already")
            return
        }

        val warmupTicks = Durations.ticks(config.getString("spawn-teleport.warmup"), 100).coerceAtLeast(1)
        val particle = runCatching { Particle.valueOf(config.getString("spawn-teleport.particle", "PORTAL")!!.uppercase()) }
            .getOrDefault(Particle.PORTAL)
        val particleCount = config.getInt("spawn-teleport.particle-count", 40)
        val soundKey = config.getString("spawn-teleport.sound", "minecraft:block.portal.travel")!!

        MiniMessage.message(player, "teleport-warmup", Placeholder.parsed("time", Durations.format(warmupTicks * 50)))

        val remaining = intArrayOf(warmupTicks.toInt())
        val task = player.scheduler.runAtFixedRate(plugin, { scheduled ->
            val p = player
            if (!p.isOnline) {
                scheduled.cancel(); active.remove(p.uniqueId); return@runAtFixedRate
            }
            p.world.spawnParticle(particle, p.location.add(0.0, 1.0, 0.0), particleCount, 0.5, 1.0, 0.5, 0.0)
            if (remaining[0] % 20 == 0) {
                p.playSound(AdventureSound.sound(Key.key(soundKey), AdventureSound.Source.MASTER, 0.6f, 1.0f))
            }
            remaining[0]--
            if (remaining[0] <= 0) {
                scheduled.cancel()
                active.remove(p.uniqueId)
                p.teleportAsync(target).thenAccept { ok ->
                    if (ok) MiniMessage.message(p, "teleport-complete")
                }
            }
        }, { active.remove(player.uniqueId) }, 1L, 1L)

        if (task != null) active[player.uniqueId] = Warmup(task, player.location.clone())
    }

    private fun cancel(uuid: UUID, notify: Boolean) {
        val warmup = active.remove(uuid) ?: return
        warmup.task.cancel()
        if (notify) plugin.server.getPlayer(uuid)?.let { MiniMessage.message(it, "teleport-cancelled") }
    }

    @EventHandler
    fun onDamage(event: EntityDamageEvent) {
        val player = event.entity as? Player ?: return
        if (config.getBoolean("spawn-teleport.cancel-on-damage", true)) cancel(player.uniqueId, true)
    }

    @EventHandler
    fun onMove(event: PlayerMoveEvent) {
        if (!config.getBoolean("spawn-teleport.cancel-on-move", false)) return
        val warmup = active[event.player.uniqueId] ?: return
        if (event.to.world != warmup.origin.world || event.to.distanceSquared(warmup.origin) > 0.25) {
            cancel(event.player.uniqueId, true)
        }
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) = cancel(event.player.uniqueId, false)
}
