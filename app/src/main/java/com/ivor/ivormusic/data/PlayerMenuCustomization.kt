package com.ivor.ivormusic.data

/** The three parts of the player's menu; an item is moved within its own. */
enum class PlayerMenuSection { ACTIONS, ROWS, CONTROLS }

/**
 * Everything the player's menu can hold, in the order Koda ships it. The
 * [id]s are stored and frozen; an item still only appears for a song it
 * applies to, wherever it was put.
 */
enum class PlayerMenuItem(val id: String, val section: PlayerMenuSection) {
    RADIO("radio", PlayerMenuSection.ACTIONS),
    PLAYLIST("playlist", PlayerMenuSection.ACTIONS),
    LIKE("like", PlayerMenuSection.ACTIONS),
    DOWNLOAD("download", PlayerMenuSection.ACTIONS),
    WATCH_VIDEO("watch_video", PlayerMenuSection.ACTIONS),
    SHARE("share", PlayerMenuSection.ACTIONS),
    REFRESH("refresh", PlayerMenuSection.ACTIONS),
    BLOCK_ARTIST("block_artist", PlayerMenuSection.ACTIONS),
    LISTEN_TOGETHER("listen_together", PlayerMenuSection.ROWS),
    SEND_FRIEND("send_friend", PlayerMenuSection.ROWS),
    ARTIST("artist", PlayerMenuSection.ROWS),
    ALBUM("album", PlayerMenuSection.ROWS),
    EQUALIZER("equalizer", PlayerMenuSection.ROWS),
    SHARE_LYRICS("share_lyrics", PlayerMenuSection.ROWS),
    STANDBY("standby", PlayerMenuSection.ROWS),
    LAYOUT("layout", PlayerMenuSection.ROWS),
    SPEED("speed", PlayerMenuSection.CONTROLS),
    PITCH("pitch", PlayerMenuSection.CONTROLS),
    VOLUME("volume", PlayerMenuSection.CONTROLS),
}

/** The player's menu as the listener arranged it. */
data class PlayerMenuCustomization(
    val order: List<PlayerMenuItem> = PlayerMenuItem.entries,
    val hidden: Set<PlayerMenuItem> = emptySet(),
) {
    val isDefault: Boolean get() = hidden.isEmpty() && order == PlayerMenuItem.entries.toList()

    /** A section's items in order, hidden ones included. */
    fun all(section: PlayerMenuSection): List<PlayerMenuItem> = order.filter { it.section == section }

    fun shown(section: PlayerMenuSection): List<PlayerMenuItem> = all(section).filter { it !in hidden }

    fun withHidden(item: PlayerMenuItem, hide: Boolean): PlayerMenuCustomization =
        copy(hidden = if (hide) hidden + item else hidden - item)

    /** This section reordered; the others stay as they are, and so does what the editor left out of [items]. */
    fun withOrder(section: PlayerMenuSection, items: List<PlayerMenuItem>): PlayerMenuCustomization =
        copy(order = PlayerMenuSection.entries.flatMap { if (it == section) all(it) - items.toSet() + items else all(it) })

    companion object {
        /** What only friends make useful, left out of the editor where there are none to have. */
        val WITH_FRIENDS = setOf(PlayerMenuItem.LISTEN_TOGETHER, PlayerMenuItem.SEND_FRIEND)

        /**
         * An item added to Koda after the order was stored goes where Koda
         * ships it: after the nearest shipped neighbour before it.
         */
        fun orderFromIds(raw: String?): List<PlayerMenuItem> {
            val stored = itemsFromIds(raw).toMutableList()
            if (stored.isEmpty()) return PlayerMenuItem.entries
            PlayerMenuItem.entries.forEachIndexed { index, item ->
                if (item in stored) return@forEachIndexed
                val before = PlayerMenuItem.entries.take(index).lastOrNull { it.section == item.section }
                stored.add(if (before == null) 0 else stored.indexOf(before) + 1, item)
            }
            return PlayerMenuSection.entries.flatMap { section -> stored.filter { it.section == section } }
        }

        fun itemsFromIds(raw: String?): List<PlayerMenuItem> = raw.orEmpty().split(',')
            .mapNotNull { id -> PlayerMenuItem.entries.firstOrNull { it.id == id } }.distinct()
    }
}
