package rps.spawn

import rps.Main
import rps.data.Database
import rps.util.Durations
import java.util.UUID

/**
 * Tracks the invite rules: send cooldown, the cap per window and pending invites.
 * Giving the invited player a spawn is the caller's job, this only says what is
 * allowed right now.
 */
class InviteManager(private val plugin: Main, private val db: Database) {

    private val config get() = plugin.config

    fun enabled(): Boolean = config.getBoolean("invites.enabled", true)
    fun inviteRadius(): Int = config.getInt("invites.invite-radius", 32)

    private fun cooldownMs() = Durations.millis(config.getString("invites.cooldown"), 60_000)
    private fun refreshMs() = Durations.millis(config.getString("invites.max-invites-refresh"), 0)
    private fun maxInvites() = config.getInt("invites.max-invites", 5)

    /** Answer to whether a player may send an invite right now. */
    sealed interface Check {
        data object Ok : Check
        data class Cooldown(val remainingMs: Long) : Check
        data object Max : Check
        data class MaxRefresh(val remainingMs: Long) : Check
    }

    fun check(sender: UUID): Check {
        val now = System.currentTimeMillis()

        val lastSent = db.first("SELECT last_sent FROM invite_cooldown WHERE uuid=?", sender.toString()) { it.getLong(1) } ?: 0L
        val cdRemaining = lastSent + cooldownMs() - now
        if (cdRemaining > 0) return Check.Cooldown(cdRemaining)

        val (used, windowStart) = usage(sender, now)
        if (used >= maxInvites()) {
            val refresh = refreshMs()
            return if (refresh > 0) Check.MaxRefresh(windowStart + refresh - now) else Check.Max
        }
        return Check.Ok
    }

    /** Records a pending invite, bumps the send cooldown and the usage counter. */
    fun record(sender: UUID, receiver: UUID) {
        val now = System.currentTimeMillis()
        db.exec(
            """INSERT INTO invites (sender, receiver, created_at) VALUES (?,?,?)
               ON CONFLICT(sender, receiver) DO UPDATE SET created_at=excluded.created_at""",
            sender.toString(), receiver.toString(), now,
        )
        db.exec(
            """INSERT INTO invite_cooldown (uuid, last_sent) VALUES (?,?)
               ON CONFLICT(uuid) DO UPDATE SET last_sent=excluded.last_sent""",
            sender.toString(), now,
        )
        val (used, windowStart) = usage(sender, now)
        db.exec(
            """INSERT INTO invite_usage (uuid, used, window_start) VALUES (?,?,?)
               ON CONFLICT(uuid) DO UPDATE SET used=excluded.used, window_start=excluded.window_start""",
            sender.toString(), used + 1, windowStart,
        )
    }

    fun pending(sender: UUID, receiver: UUID): Boolean =
        db.first("SELECT 1 FROM invites WHERE sender=? AND receiver=?", sender.toString(), receiver.toString()) { true } ?: false

    fun remove(sender: UUID, receiver: UUID) =
        db.exec("DELETE FROM invites WHERE sender=? AND receiver=?", sender.toString(), receiver.toString())

    /** Everyone with a pending invite out to this player. */
    fun sendersFor(receiver: UUID): List<UUID> =
        db.query("SELECT sender FROM invites WHERE receiver=?", receiver.toString()) { UUID.fromString(it.getString(1)) }

    /** Admin: clear a player's cooldown, usage and outgoing invites. */
    fun resetRestrictions(uuid: UUID) {
        db.exec("DELETE FROM invite_cooldown WHERE uuid=?", uuid.toString())
        db.exec("DELETE FROM invite_usage WHERE uuid=?", uuid.toString())
        db.exec("DELETE FROM invites WHERE sender=?", uuid.toString())
    }

    /** Admin: refresh the invite cap for everyone. */
    fun resetMaxAll() = db.exec("DELETE FROM invite_usage")

    /** How many were used and when the window started, resetting it once expired. */
    private fun usage(uuid: UUID, now: Long): Pair<Int, Long> {
        val row = db.first("SELECT used, window_start FROM invite_usage WHERE uuid=?", uuid.toString()) {
            it.getInt(1) to it.getLong(2)
        } ?: return 0 to now
        val refresh = refreshMs()
        return if (refresh > 0 && now - row.second >= refresh) 0 to now else row
    }
}
