package men.seeks.rps.commands

import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import men.seeks.rps.spawn.SpawnManager
import men.seeks.rps.config.MessageManager

class RPSAdminCommand(
    private val spawnManager: SpawnManager,
    private val messages: MessageManager
) : CommandExecutor {
    override fun onCommand(sender: CommandSender, command: Command, label: String, args: Array<String>): Boolean {
        // handle /rps spawn, /rps remove spawn, /rps set spawn
        return true
    }
}