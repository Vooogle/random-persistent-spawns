package rps.commands

import rps.Main
import rps.commands.admin.AdminInviteCommand
import rps.commands.admin.AdminRerollCommand
import rps.commands.admin.AdminSetCommand
import rps.commands.admin.AdminTpCommand
import rps.util.minimessage.MiniMessage
import java.util.logging.Level
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.command.TabCompleter

/**
 * Root dispatcher for the rps command. Handles registration, permission checks,
 * help output and tab completion. Add new subcommands in register.
 */
class CommandManager(private val plugin: Main) : CommandExecutor, TabCompleter {

    /** Registration order, used for help and tab completion. */
    private val primary = mutableListOf<SubCommand>()

    /** Lookup by name and by alias. */
    private val lookup = linkedMapOf<String, SubCommand>()

    fun register() {
        add(ReloadCommand(plugin))
        add(VersionCommand(plugin))
        add(TestCommand(plugin))
        add(AdminTpCommand(plugin))
        add(AdminRerollCommand(plugin))
        add(AdminSetCommand(plugin))
        add(AdminInviteCommand(plugin))

        val root = plugin.getCommand("rps")
        if (root == null) {
            plugin.logger.warning("command 'rps' missing from plugin.yml")
            return
        }
        root.setExecutor(this)
        root.tabCompleter = this
    }

    private fun add(cmd: SubCommand) {
        primary += cmd
        lookup[cmd.name.lowercase()] = cmd
        cmd.aliases.forEach { lookup[it.lowercase()] = cmd }
    }

    override fun onCommand(sender: CommandSender, command: Command, label: String, args: Array<String>): Boolean {
        if (args.isEmpty()) {
            sendHelp(sender)
            return true
        }
        val sub = lookup[args[0].lowercase()]
        if (sub == null) {
            MiniMessage.message(sender, "unknown-command")
            return true
        }
        if (!allowed(sender, sub)) {
            MiniMessage.message(sender, "no-permission")
            return true
        }
        try {
            sub.execute(sender, args.copyOfRange(1, args.size))
        } catch (error: Throwable) {
            plugin.logger.log(Level.SEVERE, "Failed to execute /$label ${args.joinToString(" ")} for ${sender.name}.", error)
            MiniMessage.message(sender, "command-error")
        }
        return true
    }

    override fun onTabComplete(sender: CommandSender, command: Command, label: String, args: Array<String>): List<String> {
        if (args.size == 1) {
            return primary
                .filter { allowed(sender, it) }
                .map { it.name }
                .filter { it.startsWith(args[0], ignoreCase = true) }
        }
        val sub = lookup[args[0].lowercase()] ?: return emptyList()
        if (!allowed(sender, sub)) return emptyList()
        return sub.tabComplete(sender, args.copyOfRange(1, args.size))
    }

    private fun allowed(sender: CommandSender, sub: SubCommand): Boolean =
        sub.permission == null || sender.hasPermission(sub.permission!!)

    private fun sendHelp(sender: CommandSender) {
        MiniMessage.message(sender, "command-help-header")
        for (sub in primary) {
            if (allowed(sender, sub)) {
                MiniMessage.message(sender, "command-help-line",
                    Placeholder.parsed("command", sub.name),
                    Placeholder.parsed("description", sub.description))
            }
        }
    }
}
