package rps.commands.admin

import rps.Main
import rps.commands.SubCommand
import rps.util.Players
import rps.util.minimessage.MiniMessage
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

/** Teleports you to a player's spawn. */
class AdminTpCommand(private val plugin: Main) : SubCommand {
    override val name = "tp"
    override val aliases = listOf("teleport")
    override val description = "Teleport to a player's spawn"
    override val permission = "rps.admin"

    override fun execute(sender: CommandSender, args: Array<String>) {
        val player = sender as? Player ?: return MiniMessage.message(sender, "players-only")
        val target = args.getOrNull(0)
            ?: return MiniMessage.message(sender, "admin-usage", Placeholder.unparsed("usage", "/rps tp <name>"))
        val uuid = Players.uuid(plugin.server, target)
            ?: return MiniMessage.message(sender, "player-not-found")
        val loc = plugin.spawnService.store.get(uuid)?.toLocation()
            ?: return MiniMessage.message(sender, "spawn-no-personal")

        player.teleportAsync(loc)
        MiniMessage.message(sender, "admin-tp", Placeholder.parsed("player", target))
    }

    override fun tabComplete(sender: CommandSender, args: Array<String>): List<String> =
        if (args.size == 1) plugin.server.onlinePlayers.map { it.name }.filter { it.startsWith(args[0], true) } else emptyList()
}
