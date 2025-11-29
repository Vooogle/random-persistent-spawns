package men.seeks.rps.commands

import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import men.seeks.rps.spawn.SpawnManager
import men.seeks.rps.config.MessageManager
import men.seeks.rps.config.ConfigManager

class SpawnCommand(
    private val spawnManager: SpawnManager,
    private val messages: MessageManager,
    private val config: ConfigManager
) : CommandExecutor {
    override fun onCommand(sender: CommandSender, command: Command, label: String, args: Array<String>): Boolean {
        if (sender !is Player) return true
        // handle /spawn, /spawn reset, /spawn share, /spawn accept
        return true
    }
}