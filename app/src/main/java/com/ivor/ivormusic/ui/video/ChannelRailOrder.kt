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
 * leave it; channels followed since join at the end, in the rail's order; and
 * every row takes the rail's current copy, so a renamed channel or a new
 * avatar shows. Returns [draft] itself when nothing changed, so a caller can
 * skip the write.
 */
internal fun refreshReorderDraft(
    draft: List<SubscribedChannel>,
    rail: List<SubscribedChannel>
): List<SubscribedChannel> {
    if (draft.isEmpty()) return rail
    val railById = rail.associateBy { it.channelId }
    val kept = draft.mapNotNull { railById[it.channelId] }.distinctBy { it.channelId }
    val keptIds = kept.mapTo(HashSet()) { it.channelId }
    val refreshed = kept + rail.filter { it.channelId !in keptIds }
    return if (refreshed == draft) draft else refreshed
}

/**
 * The ids to save for [order]: duplicates removed, and, once the
 * subscriptions have loaded, only channels still followed, so the saved order
 * does not keep growing with channels unfollowed long ago. An empty [followed]
 * set means the list has not loaded yet, and then nothing is dropped.
 */
internal fun channelOrderToSave(order: List<String>, followed: Set<String>): List<String> {
    val ids = order.filter { it.isNotBlank() }.distinct()
    return if (followed.isEmpty()) ids else ids.filter { it in followed }
}
