package com.ivor.ivormusic.ui.friends

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ivor.ivormusic.R
import com.ivor.ivormusic.cloud.CloudFriends
import com.ivor.ivormusic.cloud.FriendsRoutes
import com.ivor.ivormusic.cloud.KodaCloud
import com.ivor.ivormusic.data.KodaCopy
import com.ivor.ivormusic.data.KodaProfileCard
import com.ivor.ivormusic.data.KodaProfileStore
import com.ivor.ivormusic.data.Profile
import com.ivor.ivormusic.data.ProfileManager
import com.ivor.ivormusic.data.UpdatePromptStore
import com.ivor.ivormusic.ui.account.KodaCopyRows
import com.ivor.ivormusic.ui.account.copyWords
import com.ivor.ivormusic.ui.onboarding.BottomButtons
import com.ivor.ivormusic.ui.onboarding.CloudHero
import com.ivor.ivormusic.ui.onboarding.CloudPage
import com.ivor.ivormusic.ui.onboarding.HeroShape
import com.ivor.ivormusic.ui.onboarding.InColoursOf
import com.ivor.ivormusic.ui.onboarding.Line
import com.ivor.ivormusic.ui.onboarding.LocalTone
import com.ivor.ivormusic.ui.onboarding.Moment
import com.ivor.ivormusic.ui.onboarding.Page
import com.ivor.ivormusic.ui.onboarding.Pokeable
import com.ivor.ivormusic.ui.onboarding.Room
import com.ivor.ivormusic.ui.onboarding.TopBar
import com.ivor.ivormusic.ui.onboarding.YouHero
import com.ivor.ivormusic.ui.onboarding.tone
import com.ivor.ivormusic.ui.profile.ProfileAvatar
import com.ivor.ivormusic.ui.settings.CloudSetupLayer
import com.ivor.ivormusic.ui.settings.CloudSheet
import com.ivor.ivormusic.ui.settings.CloudSheetPage
import com.ivor.ivormusic.ui.settings.LocalVideosOn
import com.ivor.ivormusic.ui.settings.pageSheet
import com.ivor.ivormusic.ui.settings.rememberCloudSetup
import kotlinx.coroutines.delay

/** The pages of the introduction, in order. Only the ones this profile still needs are shown. */
private enum class IntroStep { HELLO, MOVE, CLOUD, YOU }

/** A page, or what Koda Cloud opened from it. */
private data class IntroShown(val step: IntroStep, val sheet: CloudSheet?) : Comparable<IntroShown> {
    override fun compareTo(other: IntroShown) = compareValuesBy(this, other, { it.step }, { it.sheet != null })
}

/**
 * Friends, introduced once to everyone who updates, and the whole way to having some: a Koda
 * profile copied from a Google one, a Koda Cloud account, an @name, and who sees what is played.
 * Made of the welcome's own pieces, so both look the same.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FriendsIntroScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val host = LocalFriendsHost.current
    // However it is left, it was seen.
    LaunchedEffect(Unit) { UpdatePromptStore(context).markFriendsIntroSeen() }

    val profileManager = remember { ProfileManager(context) }
    val profiles by profileManager.profiles.collectAsStateWithLifecycle()
    val activeProfileId by profileManager.activeProfileId.collectAsStateWithLifecycle()
    val profile = profiles.firstOrNull { it.id == activeProfileId } ?: profileManager.active()
    val cards by remember { KodaProfileStore(context) }.cards.collectAsStateWithLifecycle()
    val card = cards[profile.id] ?: KodaProfileCard()
    val cloud by KodaCloud.state.collectAsStateWithLifecycle()
    val state by CloudFriends.state.collectAsStateWithLifecycle()
    val lastCopy by KodaCopy.state.collectAsStateWithLifecycle()
    // One made earlier from another profile says nothing about this one.
    val copy = lastCopy.takeIf { it.isRunning || it.hasFailed || it.made == profile.id } ?: KodaCopy.State()
    val setup = rememberCloudSetup()

    // Settled as it opens: a page mustn't leave the row of dots because it has just been done.
    val hasMove = rememberSaveable { !profile.isLocal }
    val hasCloud = rememberSaveable { !profile.isLocal || !cloud.hasAccount }
    val steps = IntroStep.entries.filter { (it != IntroStep.MOVE || hasMove) && (it != IntroStep.CLOUD || hasCloud) }
    var step by rememberSaveable { mutableStateOf(IntroStep.HELLO) }
    // With the account made there is nothing left on its page to go back to.
    val previous = steps.lastOrNull { it < step && !(it == IntroStep.CLOUD && cloud.hasAccount) }
    val sheet = setup.pageSheet
    val leave = {
        // Nothing is made before all of it has arrived, so stopping leaves no half profile.
        KodaCopy.cancel()
        onBack()
    }
    BackHandler { if (previous != null && !copy.isRunning) step = previous else leave() }
    LaunchedEffect(step, cloud.hasAccount, sheet == null) {
        if (step == IntroStep.CLOUD && cloud.hasAccount && sheet == null) step = IntroStep.YOU
    }

    val motion = MaterialTheme.motionScheme
    val scheme = MaterialTheme.colorScheme
    val tone = scheme.tone(second = step.ordinal % 2 == 1)
    val page by animateColorAsState(tone.page, motion.defaultEffectsSpec(), label = "page")
    InColoursOf(tone) { CloudSetupLayer(setup, stepsInPage = true) }
    CompositionLocalProvider(LocalTone provides tone, LocalContentColor provides tone.onPage) {
        BoxWithConstraints(Modifier.fillMaxSize().background(page)) {
            val room = Room(width = maxWidth, height = maxHeight)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 8.dp, bottom = 16.dp)
            ) {
                TopBar(
                    at = steps.indexOf(step) + 1, count = steps.size, showing = true, onSkip = leave,
                    onClose = sheet?.let { { setup.sheet = null } },
                    skip = stringResource(if (step == IntroStep.YOU) R.string.ob_done else R.string.ob_not_now),
                )
                val slide = motion.defaultSpatialSpec<IntOffset>()
                val fade = motion.defaultEffectsSpec<Float>()
                AnimatedContent(
                    IntroShown(step, sheet), label = "step",
                    contentKey = { it.step to it.sheet?.let { open -> open::class } },
                    transitionSpec = {
                        val way = if (targetState > initialState) 1 else -1
                        (slideInHorizontally(slide) { it / 3 * way } + fadeIn(fade)) togetherWith
                            (slideOutHorizontally(slide) { -it / 3 * way } + fadeOut(fade))
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) { (shown, open) ->
                    val own = scheme.tone(second = shown.ordinal % 2 == 1)
                    CompositionLocalProvider(LocalTone provides own, LocalContentColor provides own.onPage) {
                        if (open != null) InColoursOf(own) { CloudSheetPage(setup, open) } else when (shown) {
                            IntroStep.HELLO -> Moment(
                                room, stringResource(R.string.fi_title),
                                stringResource(if (LocalVideosOn.current) R.string.fi_line_videos else R.string.fi_line)
                            ) { CloudHero(profile, card, connected = true, it) }

                            IntroStep.MOVE -> Page(
                                room, stringResource(if (profile.isLocal) R.string.fi_moved_title else R.string.fi_move_title),
                                if (profile.isLocal) stringResource(R.string.fi_moved_line, profile.name) else stringResource(R.string.fi_move_line),
                                hero = { MoveHero(profile, card, copy.counts.size, it) }
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(vertical = 20.dp)) {
                                    KodaCopyRows(copy)
                                    copyWords(copy)?.let { Line(it) }
                                }
                            }

                            IntroStep.CLOUD -> Page(
                                room, stringResource(R.string.ob_cloud_title), stringResource(R.string.ob_cloud_line),
                                hero = { CloudHero(profile, card, cloud.hasAccount, it) }
                            ) { CloudPage(isLoggedIn = false, setup, onConnectGoogle = null) }

                            IntroStep.YOU -> {
                                val hasName = state.friends.me.username != null
                                Page(
                                    room, stringResource(if (hasName) R.string.fi_ready_title else R.string.fi_name_title),
                                    stringResource(if (hasName) R.string.fi_ready_line else R.string.fi_name_line),
                                    hero = { YouHero(profile, card, it) }
                                ) { InColoursOf(own) { YouAndFriends(state, cloud.serverHasFriends) } }
                            }
                        }
                    }
                }
                AnimatedVisibility(
                    visible = sheet == null,
                    enter = fadeIn(fade) + expandVertically(motion.defaultSpatialSpec()),
                    exit = fadeOut(fade) + shrinkVertically(motion.defaultSpatialSpec())
                ) {
                    val isCopying = step == IntroStep.MOVE && !profile.isLocal
                    BottomButtons(
                        big = step == IntroStep.HELLO && !room.short,
                        short = room.short,
                        label = stringResource(
                            when {
                                step == IntroStep.HELLO -> R.string.ob_lets_go
                                isCopying && copy.isRunning -> R.string.fi_copying
                                isCopying -> if (copy.hasFailed) R.string.fi_copy_again else R.string.fi_copy
                                step == IntroStep.CLOUD -> R.string.ob_not_now
                                step == IntroStep.YOU -> if (state.friends.friends.isEmpty()) R.string.friends_add else R.string.fi_see_friends
                                else -> R.string.ob_continue
                            }
                        ),
                        quiet = step == IntroStep.CLOUD,
                        enabled = !(isCopying && copy.isRunning),
                        onBack = previous?.takeIf { !copy.isRunning }?.let { { step = it } },
                        onNext = {
                            when {
                                isCopying -> KodaCopy.start(context)
                                step == IntroStep.CLOUD -> leave()
                                step == IntroStep.YOU -> {
                                    val place = if (state.friends.friends.isEmpty()) FriendsRoutes.ADD else FriendsRoutes.LIST
                                    onBack()
                                    if (state.isOpen) host?.go?.invoke(place)
                                }
                                else -> step = steps.first { it > step && !(it == IntroStep.CLOUD && cloud.hasAccount) }
                            }
                        }
                    )
                }
            }
        }
    }
}

/** The face that is moving in. The shape turns with every part that has come along. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MoveHero(profile: Profile, card: KodaProfileCard, partsDone: Int, size: Dp) {
    var pokes by remember { mutableIntStateOf(0) }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        HeroShape(MaterialShapes.Clover8Leaf, LocalTone.current.main, partsDone + pokes, Modifier.fillMaxSize())
        Pokeable(size * 0.66f, onPoke = { pokes++ }) { modifier, life ->
            ProfileAvatar(profile = profile, card = card, modifier = modifier, life = life)
        }
    }
}

/** The @name, and whether friends see what is played, once the account's friends are open. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun YouAndFriends(state: CloudFriends.State, serverHasFriends: Boolean) {
    // A new account takes a moment to hear whether its server has friends at all.
    var waited by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(10_000)
        waited = true
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp)) {
        if (state.isOpen && state.friends.ready) {
            UsernameCard(state.friends.me.username)
            NewFriendsSee()
        } else if (waited && !serverHasFriends) Line(stringResource(R.string.fi_unsupported))
        else FriendsLoading()
    }
}
