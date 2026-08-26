package rps.commands

import rps.Main
import rps.util.minimessage.MiniMessage
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import org.bukkit.command.CommandSender

/**
 * Looks up an online player and sends the player-command message back, which is what
 * renders their head. Useful for checking head tags still work.
 */
class TestCommand(private val plugin: Main) : SubCommand {
    override val name = "test"
    override val description = "Test utilities"
    override val permission = "rps.test"

    override fun execute(sender: CommandSender, args: Array<String>) {
        if (args.getOrNull(0) != "player" || args.size < 2) {
            MiniMessage.send(sender, "<prefix> <red>Usage: /rps test player <name>")
            return
        }
        val target = plugin.server.getPlayerExact(args[1])
        if (target == null) {
            MiniMessage.send(sender, "<prefix> <red>Player not found.")
            return
        }
        // parsed, not unparsed, so the name resolves before the head tag does
        MiniMessage.message(sender, "player-command", Placeholder.parsed("player", target.name))
    }

    override fun tabComplete(sender: CommandSender, args: Array<String>): List<String> = when {
        args.size == 1 ->
            listOf("player").filter { it.startsWith(args[0], ignoreCase = true) }
        args.size == 2 && args[0].equals("player", ignoreCase = true) ->
            plugin.server.onlinePlayers.map { it.name }.filter { it.startsWith(args[1], ignoreCase = true) }
        else -> emptyList()
    }
}
