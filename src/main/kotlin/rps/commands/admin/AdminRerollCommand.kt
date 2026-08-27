package rps.commands.admin

import rps.Main
import rps.commands.SubCommand
import rps.util.Players
import rps.util.minimessage.MiniMessage
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import org.bukkit.command.CommandSender

/** Forces a player to reroll their spawn. */
class AdminRerollCommand(private val plugin: Main) : SubCommand {
    override val name = "reroll"
    override val description = "Force a player to reroll their spawn"
    override val permission = "rps.admin"

    override fun execute(sender: CommandSender, args: Array<String>) {
        val target = args.getOrNull(0)
            ?: return MiniMessage.message(sender, "admin-usage", Placeholder.unparsed("usage", "/rps reroll <name>"))
        val uuid = Players.uuid(plugin.server, target)
            ?: return MiniMessage.message(sender, "player-not-found")

        val service = plugin.spawnService
        MiniMessage.message(sender, "spawn-searching")
        service.findRandom().thenAccept { loc ->
            if (loc == null) { MiniMessage.message(sender, "spawn-none"); return@thenAccept }
            service.save(uuid, loc)
            service.store.clearRerollCooldown(uuid)
            plugin.server.getPlayer(uuid)?.let { online ->
                val killed = rps.util.SpawnKill.apply(plugin, online, "reroll.kill")
                if (!killed) online.teleportAsync(loc).thenRun { service.applyCompass(online) }
            }
            MiniMessage.message(sender, "admin-reroll", Placeholder.parsed("player", target))
        }
    }

    override fun tabComplete(sender: CommandSender, args: Array<String>): List<String> =
        if (args.size == 1) plugin.server.onlinePlayers.map { it.name }.filter { it.startsWith(args[0], true) } else emptyList()
}
