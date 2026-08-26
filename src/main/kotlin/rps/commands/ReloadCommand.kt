package rps.commands

import rps.Main
import rps.config.ConfigUpdate
import rps.util.Debug
import rps.util.minimessage.MiniMessage
import org.bukkit.command.CommandSender

class ReloadCommand(private val plugin: Main) : SubCommand {
    override val name = "reload"
    override val description = "Reload the plugin config"
    override val permission = "rps.reload"

    override fun execute(sender: CommandSender, args: Array<String>) {
        plugin.reloadConfig()
        ConfigUpdate(plugin).run()
        Debug.reload()
        MiniMessage.reload()
        MiniMessage.message(sender, "reload")
    }
}
