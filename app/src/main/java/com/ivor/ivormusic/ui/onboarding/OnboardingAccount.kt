package com.ivor.ivormusic.ui.onboarding

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ivor.ivormusic.R
import com.ivor.ivormusic.cloud.CloudFriends
import com.ivor.ivormusic.cloud.KodaCloud
import com.ivor.ivormusic.data.KodaAvatar
import com.ivor.ivormusic.data.KodaAvatarColors
import com.ivor.ivormusic.data.KodaProfileCard
import com.ivor.ivormusic.data.KodaProfileStore
import com.ivor.ivormusic.data.Profile
import com.ivor.ivormusic.data.ProfileManager
import com.ivor.ivormusic.ui.friends.NewFriendsSee
import com.ivor.ivormusic.ui.friends.UsernameCard
import com.ivor.ivormusic.ui.profile.KodaAvatarView
import com.ivor.ivormusic.ui.profile.ProfileAvatar
import com.ivor.ivormusic.ui.settings.CloudSetup
import com.ivor.ivormusic.ui.settings.CloudSetupActions
import com.ivor.ivormusic.ui.settings.ServerField
import com.ivor.ivormusic.util.rememberKodaHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ---------------- Who is listening ----------------

/** The listener's own face, large and alive. Every change to it turns the shape behind. */
@Composable
internal fun YouHero(profile: Profile, card: KodaProfileCard, size: Dp) {
    val tone = LocalTone.current
    val look = card.avatar ?: KodaAvatar.forSeed(profile.id)
    var pokes by remember { mutableStateOf(0) }
    var changes by remember { mutableStateOf(0) }
    var last by remember { mutableStateOf(look) }
    LaunchedEffect(look) {
        if (look != last) changes++
        last = look
    }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        HeroShape(MaterialShapes.Cookie12Sided, tone.main, pokes + changes, Modifier.fillMaxSize())
        Pokeable(size * 0.74f, onPoke = { pokes++ }) { modifier, life ->
            ProfileAvatar(profile = profile, card = card, modifier = modifier, life = life)
        }
    }
}

private enum class FacePart(val label: Int, val count: Int) {
    SHAPE(R.string.kp_shape, KodaAvatar.SHAPES),
    COLOR(R.string.kp_color, KodaAvatarColors.size),
    EYES(R.string.kp_eyes, KodaAvatar.EYES),
    MOUTH(R.string.kp_mouth, KodaAvatar.MOUTHS),
    EXTRA(R.string.kp_extra, KodaAvatar.EXTRAS);

    fun of(face: KodaAvatar): Int = Math.floorMod(
        when (this) {
            SHAPE -> face.shape
            COLOR -> face.color
            EYES -> face.eyes
            MOUTH -> face.mouth
            EXTRA -> face.extra
        }, count
    )

    fun on(face: KodaAvatar, value: Int): KodaAvatar = when (this) {
        SHAPE -> face.copy(shape = value)
        COLOR -> face.copy(color = value)
        EYES -> face.copy(eyes = value)
        MOUTH -> face.copy(mouth = value)
        EXTRA -> face.copy(extra = value)
    }
}

/**
 * The name and the face, made right here. The same profile is the card friends see
 * ([com.ivor.ivormusic.cloud.CloudCard]), so nothing of it is asked twice.
 */
@Composable
internal fun YouPage(profile: Profile, card: KodaProfileCard, store: KodaProfileStore, profileManager: ProfileManager) {
    val scope = rememberCoroutineScope()
    val haptics = rememberKodaHaptics()
    val tone = LocalTone.current
    val face = card.avatar ?: KodaAvatar.forSeed(profile.id)
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { store.setPhoto(profile.id, uri) }
    }

    NameField(profile, profileManager, Modifier.padding(top = 20.dp, bottom = 12.dp))
    val surprise = remember { MutableInteractionSource() }
    val photo = remember { MutableInteractionSource() }
    ButtonGroup(
        overflowIndicator = {},
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().height(ButtonDefaults.MediumContainerHeight)
    ) {
        customItem(
            buttonGroupContent = {
                FaceButton(
                    stringResource(R.string.kp_surprise), Icons.Rounded.Casino, tone.pop, tone.onPop, surprise,
                    Modifier.weight(1f).animateWidth(surprise)
                ) {
                    haptics.confirm()
                    store.setAvatar(profile.id, KodaAvatar.random())
                }
            },
            menuContent = {}
        )
        customItem(
            buttonGroupContent = {
                FaceButton(
                    stringResource(if (card.photoPath == null) R.string.kp_photo_choose else R.string.kp_photo_remove),
                    Icons.Rounded.Image, cardColor, MaterialTheme.colorScheme.onSurface, photo,
                    Modifier.weight(1f).animateWidth(photo)
                ) {
                    if (card.photoPath != null) store.clearPhoto(profile.id)
                    else photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
            },
            menuContent = {}
        )
    }

    var part by rememberSaveable { mutableStateOf(FacePart.EYES) }
    Choices(FacePart.entries.map { stringResource(it.label) }, part.ordinal, Modifier.padding(top = 20.dp)) { part = FacePart.entries[it] }
    val pop = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val fade = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    AnimatedContent(
        part, label = "facePart",
        transitionSpec = { (scaleIn(pop, initialScale = 0.92f) + fadeIn(fade)) togetherWith fadeOut(fade) },
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
    ) { shown ->
        val name = stringResource(shown.label)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(shown.count) { index ->
                FaceTile("$name ${index + 1}", index == shown.of(face), shown.on(face, index)) {
                    store.setAvatar(profile.id, shown.on(face, index))
                }
            }
            if (shown == FacePart.EXTRA) item {
                FaceTile(stringResource(R.string.kp_blush), face.blush, face.copy(blush = true), isSwitch = true) {
                    store.setAvatar(profile.id, face.copy(blush = !face.blush))
                }
            }
        }
    }
}

@Composable
private fun FaceTile(name: String, chosen: Boolean, face: KodaAvatar, isSwitch: Boolean = false, onClick: () -> Unit) {
    BigTile(
        chosen, onClick, Modifier.size(84.dp).semantics { contentDescription = name },
        isSwitch = isSwitch, padding = PaddingValues(14.dp)
    ) { KodaAvatarView(face, Modifier.fillMaxSize()) }
}

@Composable
private fun FaceButton(
    label: String, icon: ImageVector, color: Color, ink: Color, touch: MutableInteractionSource, modifier: Modifier, onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        shapes = ButtonDefaults.shapesFor(ButtonDefaults.MediumContainerHeight),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = ink),
        contentPadding = PaddingValues(horizontal = 12.dp),
        interactionSource = touch,
        modifier = modifier.fillMaxHeight()
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.labelLargeEmphasized, textAlign = TextAlign.Center, maxLines = 2)
    }
}

@Composable
private fun NameField(profile: Profile, profileManager: ProfileManager, modifier: Modifier) {
    // Null until something is typed: a name arriving from the account still shows then.
    var typed by rememberSaveable(profile.id) { mutableStateOf<String?>(null) }
    val current by rememberUpdatedState(typed)
    fun commit() {
        val name = current?.trim().orEmpty()
        if (name.isNotEmpty() && name != profileManager.get(profile.id)?.name) {
            profileManager.updateIdentity(profile.id, name = name)
        }
    }
    LaunchedEffect(typed) {
        if (typed == null) return@LaunchedEffect
        delay(700)
        commit()
    }
    DisposableEffect(profile.id) { onDispose { commit() } }

    val style = MaterialTheme.typography.headlineSmallEmphasized.copy(textAlign = TextAlign.Center, fontWeight = FontWeight.Black)
    val label = stringResource(R.string.kp_name)
    TextField(
        value = typed ?: profile.name.takeIf { it != ProfileManager.DEFAULT_LOCAL_NAME }.orEmpty(),
        onValueChange = { typed = it.take(32) },
        placeholder = { Text(stringResource(R.string.ob_you_name), style = style, modifier = Modifier.fillMaxWidth()) },
        textStyle = style,
        singleLine = true,
        shape = RoundedCornerShape(24.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = cardColor, unfocusedContainerColor = cardColor,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent
        ),
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        modifier = modifier.fillMaxWidth().semantics { contentDescription = label }
    )
}

// ---------------- Koda Cloud ----------------

/** The listener in the middle and a few friends round them; the rest turn up once Koda Cloud is on. */
@Composable
internal fun CloudHero(profile: Profile, card: KodaProfileCard, connected: Boolean, size: Dp) {
    Cast(MaterialShapes.Flower, size, isHere = { connected || it % 3 == 0 }) { room, onPoke ->
        Pokeable(room * 0.4f, onPoke = onPoke) { modifier, life ->
            ProfileAvatar(profile = profile, card = card, modifier = modifier, life = life)
        }
    }
}

/**
 * Koda Cloud, or no account at all. Koda doesn't talk anyone into signing in to Google (Harsh,
 * December 2026): here it is one plain line for whoever came looking for it. A profile has one
 * account ([com.ivor.ivormusic.data.AccountChoice]), so the line goes once there is one.
 */
@Composable
internal fun CloudPage(isLoggedIn: Boolean, setup: CloudSetup, onConnectGoogle: (() -> Unit)?) {
    val cloud by KodaCloud.state.collectAsStateWithLifecycle()
    val friends by CloudFriends.state.collectAsStateWithLifecycle()
    var otherServer by rememberSaveable { mutableStateOf(false) }
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp)
    ) {
        when {
            cloud.hasAccount -> {
                JoinedRows {
                    JoinedRow(Icons.Rounded.Check, stringResource(R.string.ob_cloud_on), stringResource(R.string.ob_hint_cloud_keys))
                }
                if (friends.isOpen && friends.friends.ready) {
                    UsernameCard(friends.friends.me.username)
                    NewFriendsSee()
                }
            }
            isLoggedIn -> JoinedRows {
                JoinedRow(Icons.Rounded.Check, stringResource(R.string.ob_account_connected), stringResource(R.string.ob_hint_session_secure))
            }
            else -> {
                CloudSetupActions(setup)
                if (otherServer) ServerField(setup.server, onChange = { setup.server = it })
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
                    if (!otherServer) QuietLink(stringResource(R.string.ob_cloud_other_server), !setup.busy) { otherServer = true }
                    if (onConnectGoogle != null) QuietLink(stringResource(R.string.ob_google_connect), !setup.busy, onConnectGoogle)
                }
            }
        }
    }
}

@Composable
private fun QuietLink(text: String, enabled: Boolean, onClick: () -> Unit) {
    TextButton(
        onClick = onClick, enabled = enabled,
        colors = ButtonDefaults.textButtonColors(contentColor = LocalTone.current.onPage.copy(alpha = 0.75f))
    ) { Text(text, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center) }
}
