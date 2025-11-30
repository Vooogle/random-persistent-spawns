// src/main/kotlin/men/seeks/rps/commands/SpawnCommand.kt
package men.seeks.rps.commands

import men.seeks.rps.RPSPlugin
import men.seeks.rps.config.ConfigManager
import men.seeks.rps.config.MessageManager
import men.seeks.rps.spawn.SpawnManager
import men.seeks.rps.spawn.SpawnShareManager
import men.seeks.rps.util.DebugLogger
import men.seeks.rps.util.PermissionUtil
import org.bukkit.Bukkit
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.command.TabCompleter
import org.bukkit.entity.Player
import org.bukkit.scheduler.BukkitRunnable

class SpawnCommand(
    private val plugin: RPSPlugin,
    private val spawnManager: SpawnManager,
    private val shareManager: SpawnShareManager,
    private val messages: MessageManager,
    private val config: ConfigManager,
    private val debug: DebugLogger,
    permissionUtil: PermissionUtil
) : CommandExecutor, TabCompleter { // <-- IMPLEMENT TabCompleter

    // --- CommandExecutor Logic ---
    override fun onCommand(sender: CommandSender, command: Command, label: String, args: Array<String>): Boolean {
        if (sender !is Player) {
            sender.sendMessage("This command is only for players.")
            return true
        }

        when {
            // Default command: /spawn (Teleport logic)
            args.isEmpty() -> {
                if (!sender.hasPermission("rps.spawn.command.teleport")) return true
                if (!config.isTeleportEnabled()) return true

                val spawn = spawnManager.getSpawn(sender) ?: run {
                    messages.send(sender, "error_no_spawn", mapOf("player" to sender.name)); return true
                }

                val delay = config.getTeleportDelay()
                messages.send(sender, "teleport_start", mapOf("delay" to delay.toString()))

                object : BukkitRunnable() {
                    override fun run() {
                        Bukkit.getScheduler().runTask(plugin, Runnable {
                            val finalLocation = spawnManager.ensureSafeAboveHighest(spawn)
                            sender.teleport(finalLocation)

                            messages.send(sender, "teleport_complete")
                            debug.logDebug("Teleported ${sender.name} to spawn at ${finalLocation.blockX},${finalLocation.blockY},${finalLocation.blockZ}")
                        })
                    }
                }.runTaskLaterAsynchronously(plugin, delay * 20L)
            }

            // Subcommand: /spawn reset
            args[0].equals("reset", true) -> {
                if (!sender.hasPermission("rps.spawn.command.reset")) return true
                spawnManager.resetSpawn(sender)
            }

            // Subcommand: /spawn share <player>
            args[0].equals("share", true) && args.size >= 2 -> {
                if (!sender.hasPermission("rps.spawn.command.share")) return true
                val target = Bukkit.getPlayerExact(args[1])
                if (target == null) {
                    messages.send(sender, "error_invalid_player"); return true
                }
                shareManager.requestShare(sender, target)
            }

            // Subcommand: /spawn accept <player>
            args[0].equals("accept", true) && args.size >= 2 -> {
                if (!sender.hasPermission("rps.spawn.command.accept")) return true
                val sharer = Bukkit.getPlayerExact(args[1])
                if (sharer == null) {
                    messages.send(sender, "error_invalid_player"); return true
                }
                shareManager.acceptShare(sender, sharer)
            }

            // Default: Do nothing if the command is unrecognized
            else -> return false
        }
        return true
    }

    // --- TabCompleter Logic ---
    override fun onTabComplete(sender: CommandSender, command: Command, label: String, args: Array<String>): List<String>? {
        val completions = mutableListOf<String>()

        when (args.size) {
            1 -> {
                if (sender.hasPermission("rps.spawn.command.reset")) completions.add("reset")
                if (sender.hasPermission("rps.spawn.command.share")) completions.add("share")
                if (sender.hasPermission("rps.spawn.command.accept")) completions.add("accept")
            }
            2 -> when (args[0].lowercase()) {
                "share" -> if (sender.hasPermission("rps.spawn.command.share")) completions.addAll(getOnlinePlayerNames())
                "accept" -> if (sender.hasPermission("rps.spawn.command.accept")) completions.addAll(getOnlinePlayerNames())
            }
            else -> return emptyList()
        }

        return completions.filter { it.startsWith(args.last(), true) }
    }

    private fun getOnlinePlayerNames(): List<String> {
        return Bukkit.getOnlinePlayers().map { it.name }
    }
}