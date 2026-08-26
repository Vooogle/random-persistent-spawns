package rps.commands.admin

import rps.Main
import rps.commands.SubCommand
import rps.util.Players
import rps.util.minimessage.MiniMessage
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import org.bukkit.command.CommandSender

/**
 * Admin invite tools. reset clears one player's cooldown, cap and pending invites.
 * max reset refreshes the cap for everyone. force sends an invite ignoring limits.
 * set makes the receiver share the sender's exact spawn.
 */
class AdminInviteCommand(private val plugin: Main) : SubCommand {
    override val name = "invite"
    override val description = "Manage invites (reset / max reset / force / set)"
    override val permission = "rps.admin"

    private val invites get() = plugin.inviteManager
    private val service get() = plugin.spawnService

    override fun execute(sender: CommandSender, args: Array<String>) {
        when (args.getOrNull(0)?.lowercase()) {
            "reset" -> reset(sender, args.getOrNull(1))
            "max" -> maxReset(sender, args.getOrNull(1))
            "force" -> forceOrSet(sender, args, force = true)
            "set" -> forceOrSet(sender, args, force = false)
            else -> usage(sender)
        }
    }

    private fun reset(sender: CommandSender, name: String?) {
        val uuid = name?.let { Players.uuid(plugin.server, it) }
            ?: return MiniMessage.message(sender, "player-not-found")
        invites.resetRestrictions(uuid)
        MiniMessage.message(sender, "admin-invite-reset", Placeholder.parsed("player", name))
    }

    private fun maxReset(sender: CommandSender, arg: String?) {
        if (!arg.equals("reset", ignoreCase = true)) return usage(sender)
        invites.resetMaxAll()
        MiniMessage.message(sender, "admin-invite-max-reset")
    }

    private fun forceOrSet(sender: CommandSender, args: Array<String>, force: Boolean) {
        val senderName = args.getOrNull(1)
        val receiverName = args.getOrNull(2)
        if (senderName == null || receiverName == null) return usage(sender)
        val senderUuid = Players.uuid(plugin.server, senderName) ?: return MiniMessage.message(sender, "player-not-found")
        val receiverUuid = Players.uuid(plugin.server, receiverName) ?: return MiniMessage.message(sender, "player-not-found")

        if (force) {
            invites.record(senderUuid, receiverUuid)
            plugin.server.getPlayer(receiverUuid)?.let {
                MiniMessage.message(it, "invite-recieve", Placeholder.parsed("player", senderName))
            }
            MiniMessage.message(
                sender, "admin-invite-force",
                Placeholder.parsed("sender", senderName), Placeholder.parsed("receiver", receiverName),
            )
        } else {
            val spawn = service.store.get(senderUuid)
                ?: return MiniMessage.message(sender, "spawn-no-personal")
            service.store.set(receiverUuid, spawn)
            plugin.server.getPlayer(receiverUuid)?.let { online ->
                spawn.toLocation()?.let { online.teleportAsync(it).thenRun { service.applyCompass(online) } }
            }
            MiniMessage.message(
                sender, "admin-invite-set",
                Placeholder.parsed("sender", senderName), Placeholder.parsed("receiver", receiverName),
            )
        }
    }

    private fun usage(sender: CommandSender) = MiniMessage.message(
        sender, "admin-usage",
        Placeholder.unparsed("usage", "/rps invite <reset <name> | max reset | force <a> <b> | set <a> <b>>"),
    )

    override fun tabComplete(sender: CommandSender, args: Array<String>): List<String> = when (args.size) {
        1 -> listOf("reset", "max", "force", "set").filter { it.startsWith(args[0], true) }
        2 -> when (args[0].lowercase()) {
            "max" -> listOf("reset").filter { it.startsWith(args[1], true) }
            else -> plugin.server.onlinePlayers.map { it.name }.filter { it.startsWith(args[1], true) }
        }
        3 -> if (args[0].lowercase() in setOf("force", "set"))
            plugin.server.onlinePlayers.map { it.name }.filter { it.startsWith(args[2], true) } else emptyList()
        else -> emptyList()
    }
}
