package men.seeks.rps.config

import men.seeks.rps.RPSPlugin
import net.kyori.adventure.text.minimessage.MiniMessage
import org.bukkit.entity.Player

class MessageManager(private val plugin: RPSPlugin) {
    private val mm = MiniMessage.miniMessage()

    fun send(player: Player, key: String, placeholders: Map<String, String> = emptyMap()) {
        val raw = plugin.config.getString("messages.$key") ?: return
        var msg = raw
        placeholders.forEach { (k, v) -> msg = msg.replace("<$k>", v) }
        player.sendMessage(mm.deserialize(msg))
    }
}