package rps.util.minimessage

import rps.Main
import rps.util.placeholders.InternalPlaceholders
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.MiniMessage as Adventure
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.OfflinePlayer
import org.bukkit.command.CommandSender
import org.bukkit.configuration.file.YamlConfiguration
import java.io.File

/**
 * The single place messages are built. Resolves the prefix and every internal
 * placeholder as a tag, and looks up lines from messages.yml. Extra resolvers can be
 * passed in for one off tags like a url.
 */
object MiniMessage {

    private const val FILE = "messages.yml"

    private val mm = Adventure.miniMessage()
    private lateinit var plugin: Main
    private lateinit var messages: YamlConfiguration
    private var prefix: String = ""
    private var icons: TagResolver = TagResolver.empty()

    fun init(plugin: Main) {
        this.plugin = plugin
        reload()
    }

    /** Re-reads messages.yml. Call after a config reload. */
    fun reload() {
        val file = File(plugin.dataFolder, FILE)
        messages = YamlConfiguration.loadConfiguration(file)
        prefix = messages.getString("prefix").orEmpty()
        icons = MessageIcons.resolver(messages.getConfigurationSection("icons"))
    }

    fun parse(input: String, player: OfflinePlayer? = null, vararg extra: TagResolver): Component {
        val resolver = TagResolver.resolver(
            Placeholder.parsed("prefix", prefix),
            InternalPlaceholders.resolvers(player),
            icons,
            MessageIcons.headResolver(),
            TagResolver.resolver(*extra),
        )
        return mm.deserialize(input, resolver)
    }

    /** Parses and sends a raw message string. */
    fun send(sender: CommandSender, input: String, vararg extra: TagResolver) {
        sender.sendMessage(parse(input, sender as? OfflinePlayer, *extra))
    }

    /** Sends a line from messages.yml, falling back to the key itself. */
    fun message(sender: CommandSender, key: String, vararg extra: TagResolver) {
        val raw = messages.getString(key) ?: key
        send(sender, raw, *extra)
    }

    /** Raw value from messages.yml, for settings kept alongside the messages. */
    fun string(key: String): String? = messages.getString(key)

    /**
     * Turns one of the papi templates in messages.yml into plain text for a
     * PlaceholderAPI request. Null when that key is not configured.
     */
    fun papi(key: String, player: OfflinePlayer? = null): String? {
        val template = messages.getString("papi.$key") ?: return null
        return PlainTextComponentSerializer.plainText().serialize(parse(template, player))
    }
}
