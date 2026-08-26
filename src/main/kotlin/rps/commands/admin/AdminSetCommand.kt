package rps.commands.admin

import rps.Main
import rps.commands.SubCommand
import rps.util.Players
import rps.util.minimessage.MiniMessage
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import org.bukkit.Location
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

/**
 * Sets a player's spawn to your position, or to coordinates you pass in. Those use
 * your world, or the configured spawn world when run from console.
 */
class AdminSetCommand(private val plugin: Main) : SubCommand {
    override val name = "set"
    override val description = "Set a player's spawn to here or given coords"
    override val permission = "rps.admin"

    override fun execute(sender: CommandSender, args: Array<String>) {
        val target = args.getOrNull(0)
            ?: return MiniMessage.message(sender, "admin-usage", Placeholder.unparsed("usage", "/rps set <player> [x y z]"))
        val uuid = Players.uuid(plugin.server, target)
            ?: return MiniMessage.message(sender, "player-not-found")

        val location: Location = if (args.size >= 4) {
            val x = args[1].toDoubleOrNull()
            val y = args[2].toDoubleOrNull()
            val z = args[3].toDoubleOrNull()
            if (x == null || y == null || z == null) {
                return MiniMessage.message(sender, "admin-usage", Placeholder.unparsed("usage", "/rps set <player> <x> <y> <z>"))
            }
            val world = (sender as? Player)?.world ?: plugin.spawnService.spawnWorld()
            Location(world, x, y, z)
        } else {
            (sender as? Player)?.location
                ?: return MiniMessage.message(sender, "admin-usage", Placeholder.unparsed("usage", "/rps set <player> <x> <y> <z>"))
        }

        plugin.spawnService.save(uuid, location)
        plugin.server.getPlayer(uuid)?.let { plugin.spawnService.applyCompass(it) }
        MiniMessage.message(
            sender, "admin-set",
            Placeholder.parsed("player", target),
            Placeholder.parsed("x", location.blockX.toString()),
            Placeholder.parsed("y", location.blockY.toString()),
            Placeholder.parsed("z", location.blockZ.toString()),
        )
    }

    override fun tabComplete(sender: CommandSender, args: Array<String>): List<String> =
        if (args.size == 1) plugin.server.onlinePlayers.map { it.name }.filter { it.startsWith(args[0], true) } else emptyList()
}
