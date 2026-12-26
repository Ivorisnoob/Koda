package com.ivor.ivormusic.data

import kotlinx.serialization.Serializable

/**
 * What one profile's YouTube account likes, as far as this device knows: the
 * ids its Liked Music last listed, and the likes and unlikes given in Koda
 * since then.
 *
 * Kept apart from Koda's own likes ([LikedSongsRepository]) rather than merged
 * into them: those are what backups and Koda Cloud carry, and a song liked on
 * YouTube is neither's to copy or to take away.
 *
 * A change stays laid over the list until YouTube's own list agrees with it.
 * That keeps an unlike made offline from being undone by the next load, and an
 * unlike just sent from coming back in a list YouTube has not updated yet.
 */
@Serializable
internal data class AccountLikes(
    val listed: Set<String> = emptySet(),
    val changes: Map<String, Change> = emptyMap(),
) {
    /** [sentAt] is null until YouTube has accepted it. */
    @Serializable
    data class Change(val liked: Boolean, val sentAt: Long? = null, val refusals: Int = 0)

    /** Everything the account likes, with the changes made here counted in. */
    val ids: Set<String>
        get() = if (changes.isEmpty()) listed
        else listed - unliked + changes.filterValues { it.liked }.keys

    /** Unliked here, and possibly still in a list YouTube has answered with. */
    val unliked: Set<String>
        get() = changes.filterValues { !it.liked }.keys

    /** What YouTube has yet to be told. */
    val waiting: Map<String, Boolean>
        get() = changes.filterValues { it.sentAt == null }.mapValues { it.value.liked }

    fun changed(id: String, liked: Boolean): AccountLikes = copy(changes = changes + (id to Change(liked)))

    /** YouTube took [liked] for [id]. Nothing to do if the user has changed it again since. */
    fun accepted(id: String, liked: Boolean, now: Long): AccountLikes {
        val change = changes[id]?.takeIf { it.liked == liked && it.sentAt == null } ?: return this
        return copy(
            listed = if (liked) listed + id else listed - id,
            changes = changes + (id to change.copy(sentAt = now)),
        )
    }

    /** YouTube would not take it. After a few times it is let go, and the account's own state shows again. */
    fun refused(id: String, liked: Boolean): AccountLikes {
        val change = changes[id]?.takeIf { it.liked == liked && it.sentAt == null } ?: return this
        return if (change.refusals + 1 >= MAX_REFUSALS) copy(changes = changes - id)
        else copy(changes = changes + (id to change.copy(refusals = change.refusals + 1)))
    }

    /**
     * YouTube listed [fresh]. A list that was cut short ([complete] false) can
     * only add: what is missing from it says nothing.
     */
    fun listed(fresh: Set<String>, complete: Boolean, now: Long): AccountLikes {
        if (!complete) return copy(listed = listed + fresh)
        return AccountLikes(
            listed = fresh,
            changes = changes.filter { (id, change) ->
                val sentAt = change.sentAt ?: return@filter true
                (id in fresh) != change.liked && now - sentAt in 0 until SETTLE_MS
            },
        )
    }

    companion object {
        /** How long a sent change outweighs a list that does not show it yet. */
        const val SETTLE_MS = 10 * 60_000L
        const val MAX_REFUSALS = 5

        private val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")

        /** Whether [song] is one YouTube knows. A download is, whatever its source says; a device file is not. */
        fun knows(song: Song): Boolean = VIDEO_ID.matches(song.id) &&
            (song.source == SongSource.YOUTUBE || !song.id.all { it.isDigit() })
    }
}
