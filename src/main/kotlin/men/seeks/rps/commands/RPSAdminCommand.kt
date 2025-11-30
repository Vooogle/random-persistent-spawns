// src/main/kotlin/men/seeks/rps/commands/RPSAdminCommand.kt
package men.seeks.rps.commands

import men.seeks.rps.RPSPlugin
import men.seeks.rps.config.ConfigManager
import men.seeks.rps.config.MessageManager
import men.seeks.rps.spawn.SpawnManager
import men.seeks.rps.util.DebugLogger
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.command.TabCompleter
import org.bukkit.entity.Player

class RPSAdminCommand(
    private val plugin: RPSPlugin,
    private val spawnManager: SpawnManager,
    private val messages: MessageManager,
    private val debug: DebugLogger,
    private val config: ConfigManager // Needed for reload functionality
) : CommandExecutor, TabCompleter {

    // --- CommandExecutor Logic ---
    override fun onCommand(sender: CommandSender, command: Command, label: String, args: Array<String>): Boolean {
        if (args.isEmpty()) {
            messages.send(sender, "admin_help") // Assume you'll add a help message
            return true
        }

        when (args[0].lowercase()) {
            "reload" -> {
                if (!sender.hasPermission("rps.admin.reload")) return true
                plugin.onDisable() // Cleanly shut down managers
                plugin.onEnable()  // Reinitialize all managers and config
                messages.send(sender, "config_reloaded") // Assume you'll add a reload message
                debug.logBasic("RPS config and managers reloaded by ${sender.name}")
            }
            "spawn" -> {
                if (!sender.hasPermission("rps.admin.spawn")) return true
                if (args.size < 2) return true
                val target = Bukkit.getPlayerExact(args[1]) ?: run {
                    messages.send(sender, "error_invalid_player"); return true
                }
                val loc = spawnManager.getSpawn(target) ?: run {
                    messages.send(sender, "error_no_spawn", mapOf("player" to target.name)); return true
                }
                if (sender is Player) {
                    val final = spawnManager.ensureSafeAboveHighest(loc)
                    sender.teleportAsync(final)
                    messages.send(sender, "admin_spawn", mapOf("player" to target.name))
                    debug.logDebug("Admin teleported ${sender.name} to ${target.name}'s spawn")
                }
            }
            "remove" -> {
                if (!sender.hasPermission("rps.admin.remove")) return true
                if (args.size < 3 || args[1].lowercase() != "spawn") return true
                val target = Bukkit.getPlayerExact(args[2]) ?: run {
                    messages.send(sender, "error_invalid_player"); return true
                }
                // Ephemeral removal; persistence handled by backend if present
                target.effectivePermissions
                    .map { it.permission }
                    .filter { it.startsWith("rps.spawn.location.") }
                    .forEach {
                        val attachment = target.addAttachment(plugin)
                        attachment.unsetPermission(it)
                    }
                messages.send(sender, "admin_remove", mapOf("player" to target.name))
                debug.logDebug("Admin removed spawn for ${target.name}")
            }
            "set" -> {
                if (!sender.hasPermission("rps.admin.set")) return true
                if (args.size < 3 || args[1].lowercase() != "spawn") return true
                val target = Bukkit.getPlayerExact(args[2]) ?: run {
                    messages.send(sender, "error_invalid_player"); return true
                }
                val loc: Location? = if (sender is Player) sender.location else null
                if (loc == null) return true
                spawnManager.setSpawn(target, loc)
                messages.send(sender, "admin_set", mapOf("player" to target.name))
                debug.logDebug("Admin set spawn for ${target.name}")
            }
        }
        return true
    }

    // --- TabCompleter Logic ---
    override fun onTabComplete(sender: CommandSender, command: Command, label: String, args: Array<String>): List<String>? {
        val completions = mutableListOf<String>()

        when (args.size) {
            1 -> {
                if (sender.hasPermission("rps.admin.spawn")) completions.add("spawn")
                if (sender.hasPermission("rps.admin.remove")) completions.add("remove")
                if (sender.hasPermission("rps.admin.set")) completions.add("set")
                if (sender.hasPermission("rps.admin.reload")) completions.add("reload")
            }
            2 -> when (args[0].lowercase()) {
                "spawn" -> if (sender.hasPermission("rps.admin.spawn")) completions.addAll(getOnlinePlayerNames())
                "remove", "set" -> completions.add("spawn")
            }
            3 -> when (args[0].lowercase()) {
                "remove", "set" -> if (sender.hasPermission("rps.admin.${args[0].lowercase()}")) completions.addAll(getOnlinePlayerNames())
            }
            else -> return emptyList()
        }

        return completions.filter { it.startsWith(args.last(), true) }
    }

    private fun getOnlinePlayerNames(): List<String> {
        return Bukkit.getOnlinePlayers().map { it.name }
    }
}