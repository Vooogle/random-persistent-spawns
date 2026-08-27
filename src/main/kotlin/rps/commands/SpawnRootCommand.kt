package rps.commands

import rps.Main
import rps.spawn.InviteManager
import rps.util.Players
import rps.util.minimessage.MiniMessage
import rps.util.Durations
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.command.TabCompleter
import org.bukkit.entity.Player

/**
 * The player facing spawn command. With no arguments it teleports you to your own
 * spawn, which is off by default. reroll rolls a new one, invite offers your area to
 * another player, and accept takes someone up on their invite.
 */
class SpawnRootCommand(private val plugin: Main) : CommandExecutor, TabCompleter {

    private val service get() = plugin.spawnService
    private val invites get() = plugin.inviteManager

    override fun onCommand(sender: CommandSender, command: Command, label: String, args: Array<String>): Boolean {
        val player = sender as? Player ?: run {
            MiniMessage.message(sender, "players-only")
            return true
        }
        when (args.getOrNull(0)?.lowercase()) {
            null -> teleport(player)
            "reroll" -> reroll(player)
            "invite" -> invite(player, args.getOrNull(1))
            "accept" -> accept(player, args.getOrNull(1))
            else -> MiniMessage.message(player, "unknown-command")
        }
        return true
    }

    private fun teleport(player: Player) {
        if (!player.hasPermission("spawn.use")) { MiniMessage.message(player, "no-permission"); return }
        plugin.teleportManager.start(player)
    }

    private fun reroll(player: Player) {
        if (!player.hasPermission("spawn.reroll")) { MiniMessage.message(player, "no-permission"); return }
        if (!plugin.config.getBoolean("reroll.enabled", true)) { MiniMessage.message(player, "reroll-disabled"); return }

        val cooldownMs = Durations.millis(plugin.config.getString("reroll.cooldown"), 0)
        val remaining = service.store.lastReroll(player.uniqueId) + cooldownMs - System.currentTimeMillis()
        if (remaining > 0) {
            MiniMessage.message(player, "reroll-cooldown", Placeholder.parsed("cooldown", Durations.format(remaining)))
            return
        }

        MiniMessage.message(player, "spawn-searching")
        service.findRandom().thenAccept { loc ->
            if (loc == null) { MiniMessage.message(player, "spawn-none"); return@thenAccept }
            service.save(player.uniqueId, loc)
            service.store.markReroll(player.uniqueId)
            val killed = rps.util.SpawnKill.apply(plugin, player, "reroll.kill")
            if (!killed) {
                if (plugin.config.getBoolean("spawn.teleport-on-reroll", true)) {
                    player.teleportAsync(loc).thenRun { service.applyCompass(player) }
                } else {
                    service.applyCompass(player)
                }
            }
            MiniMessage.message(player, "reroll-command")
        }
    }

    private fun invite(player: Player, targetName: String?) {
        if (!player.hasPermission("spawn.invite")) { MiniMessage.message(player, "no-permission"); return }
        if (!invites.enabled()) { MiniMessage.message(player, "invite-disabled"); return }
        if (targetName == null) {
            MiniMessage.message(player, "admin-usage", Placeholder.unparsed("usage", "/spawn invite <player>"))
            return
        }

        val target = plugin.server.getPlayerExact(targetName)
        if (target == null) { MiniMessage.message(player, "player-not-found"); return }
        if (target.uniqueId == player.uniqueId) { MiniMessage.message(player, "invite-self"); return }
        if (invites.pending(player.uniqueId, target.uniqueId)) { MiniMessage.message(player, "invite-already"); return }

        when (val check = invites.check(player.uniqueId)) {
            is InviteManager.Check.Cooldown ->
                MiniMessage.message(player, "invite-cooldown", Placeholder.parsed("cooldown", Durations.format(check.remainingMs)))
            InviteManager.Check.Max -> MiniMessage.message(player, "invite-max")
            is InviteManager.Check.MaxRefresh ->
                MiniMessage.message(player, "invite-max-refresh", Placeholder.parsed("time", Durations.format(check.remainingMs)))
            InviteManager.Check.Ok -> {
                invites.record(player.uniqueId, target.uniqueId)
                MiniMessage.message(player, "invite-command", Placeholder.parsed("player", target.name))
                MiniMessage.message(target, "invite-recieve", Placeholder.parsed("player", player.name))
            }
        }
    }

    private fun accept(player: Player, senderName: String?) {
        if (!player.hasPermission("spawn.accept")) { MiniMessage.message(player, "no-permission"); return }
        if (senderName == null) {
            MiniMessage.message(player, "admin-usage", Placeholder.unparsed("usage", "/spawn accept <player>"))
            return
        }

        val senderUuid = Players.uuid(plugin.server, senderName)
        if (senderUuid == null || !invites.pending(senderUuid, player.uniqueId)) {
            MiniMessage.message(player, "invite-none"); return
        }
        val senderSpawn = service.store.get(senderUuid)?.toLocation()
        if (senderSpawn == null) { MiniMessage.message(player, "spawn-none"); return }

        MiniMessage.message(player, "spawn-searching")
        service.findNear(senderSpawn, invites.inviteRadius()).thenAccept { loc ->
            if (loc == null) { MiniMessage.message(player, "spawn-none"); return@thenAccept }
            service.save(player.uniqueId, loc)
            invites.remove(senderUuid, player.uniqueId)
            val killed = rps.util.SpawnKill.apply(plugin, player, "invites.kill")
            if (!killed) player.teleportAsync(loc).thenRun { service.applyCompass(player) }
            MiniMessage.message(player, "invite-accepted", Placeholder.parsed("player", senderName))
            plugin.server.getPlayer(senderUuid)?.let {
                MiniMessage.message(it, "invite-accepted-recieve", Placeholder.parsed("player", player.name))
            }
        }
    }

    override fun onTabComplete(sender: CommandSender, command: Command, label: String, args: Array<String>): List<String> = when {
        args.size == 1 -> listOf("reroll", "invite", "accept").filter { it.startsWith(args[0], ignoreCase = true) }
        args.size == 2 && args[0].lowercase() in setOf("invite", "accept") ->
            plugin.server.onlinePlayers.map { it.name }.filter { it.startsWith(args[1], ignoreCase = true) }
        else -> emptyList()
    }
}
