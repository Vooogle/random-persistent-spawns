package rps.commands

import org.bukkit.command.CommandSender

/** One rps subcommand. Implement this and register it in CommandManager. */
interface SubCommand {
    val name: String
    val description: String

    /** Extra names that route to this subcommand. */
    val aliases: List<String> get() = emptyList()

    /** Permission node required, or null for everyone. */
    val permission: String?

    fun execute(sender: CommandSender, args: Array<String>)

    /** Suggestions for the argument being typed, after the subcommand name. */
    fun tabComplete(sender: CommandSender, args: Array<String>): List<String> = emptyList()
}
