package rps.util.placeholders

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver
import org.bukkit.OfflinePlayer

/**
 * Placeholder registry that works without PlaceholderAPI. Registered keys become tags
 * in messages, and the hook exposes the same list to PlaceholderAPI when it is
 * installed.
 */
object InternalPlaceholders {

    private val registry = linkedMapOf<String, (OfflinePlayer?) -> String>()

    fun register(key: String, resolver: (OfflinePlayer?) -> String) {
        registry[key.lowercase()] = resolver
    }

    /** Resolves one key, used by the PlaceholderAPI expansion. */
    fun resolve(key: String, player: OfflinePlayer?): String? =
        registry[key.lowercase()]?.invoke(player)

    /** Every registered placeholder as a message tag. */
    fun resolvers(player: OfflinePlayer? = null): TagResolver {
        val builder = TagResolver.builder()
        for ((key, resolver) in registry) {
            builder.resolver(Placeholder.parsed(key, resolver(player)))
        }
        return builder.build()
    }
}
