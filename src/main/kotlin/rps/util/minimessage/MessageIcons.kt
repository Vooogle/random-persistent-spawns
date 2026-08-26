package rps.util.minimessage

import java.util.UUID
import java.util.function.BiFunction
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.`object`.ObjectContents
import net.kyori.adventure.text.`object`.PlayerHeadObjectContents
import net.kyori.adventure.text.minimessage.tag.Tag
import net.kyori.adventure.text.minimessage.tag.resolver.ArgumentQueue
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver
import org.bukkit.configuration.ConfigurationSection

/**
 * Turns the configured player heads into message tags. An icon named rps becomes the
 * icon_rps tag in any message.
 */
object MessageIcons {

    fun resolver(icons: ConfigurationSection?): TagResolver {
        val declared = icons ?: return TagResolver.empty()
        val tags = declared.getKeys(false).mapNotNull { name ->
            declared.getConfigurationSection(name)
                ?.let(::readIcon)
                ?.let { icon -> Placeholder.component("icon_${name.lowercase()}", render(icon)) }
        }
        return TagResolver.resolver(tags)
    }

    /**
     * The head tag, which takes a player name and an optional hat flag. Nothing
     * registers this by default, so without it the raw text shows up in chat.
     */
    fun headResolver(): TagResolver = TagResolver.resolver(
        "head",
        BiFunction { args: ArgumentQueue, _ ->
            val name = args.popOr("<head> needs a player name").value()
            val hat = if (args.hasNext()) args.pop().value().toBooleanStrictOrNull() ?: true else true
            Tag.selfClosingInserting(head(ObjectContents.playerHead().name(name).hat(hat).build()))
        },
    )

    /** Null without a texture, so a half written entry just leaves the tag out. */
    private fun readIcon(section: ConfigurationSection): PlayerIcon? {
        val texture = section.getString("texture")?.takeIf(String::isNotBlank) ?: return null
        return PlayerIcon(
            texture = texture,
            id = section.getString("id")?.let { stored -> runCatching { UUID.fromString(stored) }.getOrNull() },
            hat = section.getBoolean("hat", true)
        )
    }

    private fun render(icon: PlayerIcon): Component {
        val builder = ObjectContents.playerHead()
            .profileProperty(PlayerHeadObjectContents.property("textures", icon.texture))
            .hat(icon.hat)
        icon.id?.let(builder::id)
        return head(builder.build())
    }

    /**
     * Heads carry their own style, and colour tags apply that colour to the head
     * itself, which tints the face. Pinning white keeps the skin colours intact
     * whatever the rest of the message does.
     */
    private fun head(contents: PlayerHeadObjectContents): Component =
        Component.`object`(contents).color(NamedTextColor.WHITE)

    private data class PlayerIcon(val texture: String, val id: UUID?, val hat: Boolean)
}
