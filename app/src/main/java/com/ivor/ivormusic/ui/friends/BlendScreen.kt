package com.ivor.ivormusic.ui.friends

import android.animation.ValueAnimator
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ivor.ivormusic.R
import com.ivor.ivormusic.cloud.CloudFriends
import com.ivor.ivormusic.cloud.FriendsState
import com.ivor.ivormusic.data.PlaylistRepository
import com.ivor.ivormusic.ui.settings.CloudConfirm
import com.ivor.ivormusic.ui.settings.CloudNote
import com.ivor.ivormusic.ui.settings.SettingsCard
import com.ivor.ivormusic.ui.settings.SettingsDetailScaffold
import com.ivor.ivormusic.ui.settings.SettingsRow
import com.ivor.ivormusic.util.rememberKodaHaptics
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * A blend: how much two people have in common, and fifty songs out of both,
 * each marked with whose it is. Opening it brings the two pictures together
 * and counts the number up, once a visit.
 */
@Composable
fun BlendScreen(blendId: String, onBack: () -> Unit) {
    val state by CloudFriends.state.collectAsStateWithLifecycle()
    val friends = state.friends
    val host = LocalFriendsHost.current ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val runner = rememberFriendsRunner()
    val blend = friends.blends.firstOrNull { it.blend == blendId }
    var ending by remember { mutableStateOf(false) }
    val friend = friends.friend(blend?.with)
    val name = friend?.name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.friends_someone)
    LeaveWithoutFriends(state, onBack)

    SettingsDetailScaffold(title = stringResource(R.string.friends_blend), onBack = onBack, itemSpacing = 2.dp) {
        if (blend == null) {
            item(key = "gone") {
                // Just answered: it takes a moment to come.
                if (friends.ready && "blend_answer" !in friends.busy) FriendsEmpty(
                    stringResource(R.string.friends_blend_gone_title), stringResource(R.string.friends_blend_gone_body),
                    mood = com.ivor.ivormusic.ui.components.CatMood.Puzzled,
                ) else FriendsLoading()
            }
            return@SettingsDetailScaffold
        }
        if (state.isOffline) item(key = "offline") {
            Box(Modifier.padding(bottom = 12.dp)) { CloudNote(Icons.Rounded.CloudOff, stringResource(R.string.friends_offline)) }
        }
        item(key = "hero") { BlendHero(friends.me, friend, name, blend) }
        if (blend.isReady && blend.songs.isNotEmpty()) {
            val items = blend.songs.map { it.item }
            item(key = "play") {
                Row(Modifier.padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { host.play(items, 0) }, shape = RoundedCornerShape(24.dp), modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
                        Icon(Icons.Rounded.PlayArrow, null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.friends_play), fontWeight = FontWeight.Bold)
                    }
                    FilledTonalButton(onClick = { host.play(items.shuffled(), 0) }, shape = RoundedCornerShape(24.dp), modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
                        Icon(Icons.Rounded.Shuffle, null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.friends_shuffle), fontWeight = FontWeight.Bold)
                    }
                }
            }
            itemsIndexed(blend.songs, key = { index, it -> "song:$index:${it.item.youtubeId}" }) { index, song ->
                FriendsRow(
                    song.item.title, index, blend.songs.size, onClick = { host.play(items, index) },
                    leading = { ItemArtwork(song.item, 48.dp) },
                    trailing = { WhoseMark(song.whose, friends.me, friend, name) },
                ) { RowNote(song.item.artist) }
            }
        }
        item(key = "more") {
            Column(Modifier.padding(top = 24.dp)) {
                SettingsCard {
                    if (blend.isReady && blend.songs.isNotEmpty()) SettingsRow(
                        Icons.AutoMirrored.Rounded.PlaylistAdd, stringResource(R.string.friends_blend_save), stringResource(R.string.friends_blend_save_note),
                        onClick = {
                            scope.launch {
                                val word = try {
                                    val own = PlaylistRepository(context.applicationContext)
                                    own.addSongsToPlaylist(
                                        own.createPlaylist(context.getString(R.string.friends_blend_with, name), context.getString(R.string.friends_blend_saved_about)),
                                        blend.songs.mapNotNull { it.item.toSong() },
                                    )
                                    R.string.friends_playlist_copied
                                } catch (e: kotlinx.coroutines.CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    R.string.friends_error_general
                                }
                                Toast.makeText(context, context.getString(word), Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                    SettingsRow(
                        Icons.Rounded.Close, stringResource(R.string.friends_blend_end), stringResource(R.string.friends_blend_end_note),
                        onClick = { ending = true }, tint = MaterialTheme.colorScheme.error, titleColor = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
    if (ending) CloudConfirm(
        Icons.Rounded.Close, stringResource(R.string.friends_blend_end_title, name), stringResource(R.string.friends_blend_end_body),
        stringResource(R.string.friends_blend_end), onDismiss = { ending = false },
        onConfirm = {
            ending = false
            runner.run("blend_end", "blend" to blendId, onDone = onBack)
        },
        destructive = true,
    )
}

/** The two people and what they have in common; the pictures come together on springs and the number counts up behind them. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BlendHero(me: FriendsState.Me, friend: FriendsState.Friend?, name: String, blend: FriendsState.Blend) {
    val haptics = rememberKodaHaptics()
    val still = remember { !ValueAnimator.areAnimatorsEnabled() }
    var revealed by rememberSaveable(blend.blend, blend.week, blend.isReady) { mutableStateOf(false) }
    // 0 is apart, 1 is overlapping.
    val together = remember { Animatable(if (revealed || still) 1f else 0f) }
    val count = remember { Animatable(if (revealed || still) 1f else 0f) }
    LaunchedEffect(blend.isReady, blend.week) {
        if (!blend.isReady || revealed || still) {
            if (!blend.isReady) together.snapTo(if (still) 1f else 0f)
            return@LaunchedEffect
        }
        together.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
        haptics.confirm()
        count.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
        revealed = true
    }
    val colors = MaterialTheme.colorScheme
    Surface(color = colors.tertiaryContainer, contentColor = colors.onTertiaryContainer, shape = RoundedCornerShape(40.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.fillMaxWidth().height(132.dp), contentAlignment = Alignment.Center) {
                FriendPicture(
                    friend?.picture, name, blend.with, 116.dp,
                    Modifier.graphicsLayer {
                        translationX = (96.dp - 52.dp * together.value).toPx()
                        rotationZ = 14f * (1f - together.value)
                    },
                )
                FriendPicture(
                    me.picture, me.name, me.accountId, 116.dp,
                    Modifier.graphicsLayer {
                        translationX = -(96.dp - 52.dp * together.value).toPx()
                        rotationZ = -14f * (1f - together.value)
                    },
                )
            }
            if (blend.isReady) {
                val percent = stringResource(R.string.friends_blend_percent, blend.matchPercent)
                Text(
                    stringResource(R.string.friends_blend_percent, (blend.matchPercent * count.value).roundToInt()),
                    style = MaterialTheme.typography.displayLargeEmphasized, fontWeight = FontWeight.Black,
                    // The number as it ends, not every step on the way.
                    modifier = Modifier.clearAndSetSemantics { contentDescription = percent },
                )
                Text(
                    stringResource(
                        when {
                            blend.matchPercent >= 70 -> R.string.friends_blend_high
                            blend.matchPercent >= 35 -> R.string.friends_blend_middle
                            else -> R.string.friends_blend_low
                        },
                        name,
                    ),
                    style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
                )
                Text(stringResource(R.string.friends_blend_weekly), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
            } else {
                Text(
                    stringResource(if (blend.needsSample) R.string.friends_blend_making else R.string.friends_blend_waiting, name),
                    style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, textAlign = TextAlign.Center,
                )
                Text(stringResource(R.string.friends_blend_waiting_body, name), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            }
        }
    }
}

/** Whose song it is, as their picture, or both. */
@Composable
private fun WhoseMark(whose: FriendsState.Whose, me: FriendsState.Me, friend: FriendsState.Friend?, name: String) {
    val mine = Triple(me.accountId, me.name, me.picture)
    val theirs = Triple(friend?.accountId.orEmpty(), name, friend?.picture)
    val said = when (whose) {
        FriendsState.Whose.BOTH -> stringResource(R.string.friends_blend_both)
        FriendsState.Whose.ME -> stringResource(R.string.friends_you)
        FriendsState.Whose.THEM -> name
    }
    PictureStack(
        when (whose) {
            FriendsState.Whose.BOTH -> listOf(mine, theirs)
            FriendsState.Whose.ME -> listOf(mine)
            FriendsState.Whose.THEM -> listOf(theirs)
        },
        28.dp, Modifier.clearAndSetSemantics { contentDescription = said },
    )
}
