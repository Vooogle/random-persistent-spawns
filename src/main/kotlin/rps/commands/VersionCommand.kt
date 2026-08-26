package rps.commands

import rps.Main
import rps.util.minimessage.MiniMessage
import org.bukkit.command.CommandSender

class VersionCommand(private val plugin: Main) : SubCommand {
    override val name = "version"
    override val description = "Show the plugin version"
    override val permission = "rps.version"

    override fun execute(sender: CommandSender, args: Array<String>) {
        MiniMessage.message(sender, "version")
    }
}
