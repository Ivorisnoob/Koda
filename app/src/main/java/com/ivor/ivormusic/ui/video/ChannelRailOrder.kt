package com.ivor.ivormusic.ui.video

import com.ivor.ivormusic.data.SubscribedChannel

/*
 * The hand-arranged channel rail order, kept free of Compose so it can be
 * unit tested. The screen holds the saved ids and the reorder draft; these
 * functions decide what the rail and the Arrange list show from them.
 */

/**
 * The rail in its saved hand-arranged order: every followed channel in
 * [savedOrder] first, in that order, then anything followed since it was
 * saved, sorted by [newcomers], so a new follow is never lost. Ids in
 * [savedOrder] that are no longer followed are skipped.
 */
internal fun arrangeChannels(
    savedOrder: List<String>,
    channels: List<SubscribedChannel>,
    newcomers: Comparator<SubscribedChannel>
): List<SubscribedChannel> {
    val byId = channels.associateBy { it.channelId }
    val arranged = savedOrder.mapNotNull { byId[it] }.distinctBy { it.channelId }
    val arrangedIds = arranged.mapTo(HashSet()) { it.channelId }
    return arranged + channels.filter { it.channelId !in arrangedIds }.sortedWith(newcomers)
}

/**
 * The Arrange list brought up to date with the rail after the subscriptions
 * changed underneath it. The draft keeps its own order for every channel still
 * followed, so a drag in progress is not undone; channels no longer followed
 * leave it; a channel that [savedOrder] already places, such as an account's
 * arriving after the device's own, goes back to that place; channels followed
 * since join at the end, in the rail's order; and every row takes the rail's
 * current copy, so a renamed channel or a new avatar shows. Returns [draft]
 * itself when nothing changed, so a caller can skip the write.
 */
internal fun refreshReorderDraft(
    draft: List<SubscribedChannel>,
    rail: List<SubscribedChannel>,
    savedOrder: List<String> = emptyList()
): List<SubscribedChannel> {
    if (draft.isEmpty()) return rail
    val railById = rail.associateBy { it.channelId }
    val kept = draft.map { it.channelId }.filter { it in railById }.distinct()
    val placed = withSavedPlaces(kept, savedOrder.filter { it in railById }, savedOrder)
    val placedIds = placed.toHashSet()
    val refreshed = placed.map { railById.getValue(it) } + rail.filter { it.channelId !in placedIds }
    return if (refreshed == draft) draft else refreshed
}

/**
 * The ids to save for [order], duplicates removed. When [complete] says the
 * subscriptions are all here, only channels in [followed] are kept, so the
 * saved order does not keep growing with channels unfollowed long ago. When
 * they are not, a channel in [saved] but missing from [order] may only be
 * waiting for the account to load, so it keeps its place.
 */
internal fun channelOrderToSave(
    order: List<String>,
    saved: List<String>,
    followed: Set<String>,
    complete: Boolean
): List<String> {
    val ids = order.filter { it.isNotBlank() }.distinct()
    return if (complete) ids.filter { it in followed } else withSavedPlaces(ids, saved, saved)
}

/**
 * [ids] with each of [missing] put back right after the nearest channel ahead
 * of it in [savedOrder], or first when there is none.
 */
private fun withSavedPlaces(
    ids: List<String>,
    missing: List<String>,
    savedOrder: List<String>
): List<String> {
    val wanted = missing.toHashSet()
    val present = ids.toHashSet()
    val result = ids.toMutableList()
    var previous: String? = null
    for (id in savedOrder) {
        if (id.isBlank()) continue
        if (id in wanted && present.add(id)) {
            result.add(previous?.let { result.indexOf(it) + 1 } ?: 0, id)
        }
        if (id in present) previous = id
    }
    return result
}
