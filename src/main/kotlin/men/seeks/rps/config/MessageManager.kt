// src/main/kotlin/men/seeks/rps/config/MessageManager.kt
package men.seeks.rps.config

import men.seeks.rps.RPSPlugin
import net.kyori.adventure.text.minimessage.MiniMessage
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

class MessageManager(private val plugin: RPSPlugin, private val config: ConfigManager) { // <-- ADDED ConfigManager to constructor
    private val mm = MiniMessage.miniMessage()

    fun send(recipient: CommandSender, key: String, placeholders: Map<String, String> = emptyMap()) {
        val raw = config.getMessage(key) ?: return
        var msg = raw

        // 1. Handle the special interactive button component
        if (msg.contains("<accept_button>")) {
            val buttonTemplate = config.getAcceptButtonTemplate()
            var processedButton = buttonTemplate

            // 1a. Replace placeholders specific to the button command (e.g., <sharer> in the command string)
            placeholders.forEach { (k, v) ->
                // Note: The placeholders map contains the necessary value (e.g., sharer's name)
                processedButton = processedButton.replace("<$k>", v)
            }

            // 1b. Inject the fully processed button string into the main message body
            msg = msg.replace("<accept_button>", processedButton)
        }

        // 2. Handle all standard placeholders in the final message (e.g., <sharer>, <sharee>, <delay>)
        // This must be done after injecting the button string.
        placeholders.forEach { (k, v) ->
            msg = msg.replace("<$k>", v)
        }

        recipient.sendMessage(mm.deserialize(msg))
    }

    fun send(player: Player, key: String, placeholders: Map<String, String> = emptyMap()) {
        send(player as CommandSender, key, placeholders)
    }
}