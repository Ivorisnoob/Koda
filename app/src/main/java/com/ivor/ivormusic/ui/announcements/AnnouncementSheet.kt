package com.ivor.ivormusic.ui.announcements

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import coil.compose.AsyncImage
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.announcements.AnnouncementOccurrence
import com.ivor.ivormusic.data.announcements.AnnouncementShow
import com.ivor.ivormusic.data.announcements.AnnouncementStyle
import com.ivor.ivormusic.data.announcements.AnnouncementType
import com.ivor.ivormusic.ui.components.AdaptiveModalSheet
import com.ivor.ivormusic.util.rememberKodaHaptics
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * One announcement, the way "What's new" greets an update: a hero in the
 * entry's style, its title, the Markdown body, and the way out.
 *
 * The body scrolls and the buttons do not, so a long note never pushes its own
 * button off a short or landscape screen. With a picture the hero leads with
 * it; without one, the style's expressive shape springs in (and a celebration
 * keeps turning, slowly), still when the system has animations off.
 *
 * [onAction] is the entry's own button (`button` and `link`), [onClose] every
 * other way out, and [onStop] the "Don't show again" of a daily entry.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AnnouncementSheet(
    occurrence: AnnouncementOccurrence,
    resolve: (String) -> String?,
    onAction: () -> Unit,
    onClose: () -> Unit,
    onStop: (() -> Unit)? = null,
) {
    val announcement = occurrence.announcement
    val haptics = rememberKodaHaptics()
    val look = announcementLook(announcement.style, MaterialTheme.colorScheme)
    val heroImage = remember(announcement.image) { announcement.image?.let(resolve) }

    AdaptiveModalSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(32.dp),
                    color = look.container,
                    contentColor = look.onContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (heroImage != null) {
                            AsyncImage(
                                model = heroImage,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .padding(8.dp)
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(26.dp))
                                    .background(look.onContainer.copy(alpha = 0.08f)),
                            )
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = 24.dp,
                                    end = 24.dp,
                                    top = if (heroImage != null) 12.dp else 28.dp,
                                    bottom = 24.dp,
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            if (heroImage == null) {
                                SpringingBadge(look)
                                Spacer(Modifier.height(20.dp))
                            }
                            KickerChip(text = kicker(occurrence), look = look)
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = announcement.title,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.semantics { heading() },
                            )
                        }
                    }
                }
                if (announcement.body.isNotBlank()) {
                    MarkdownContent(
                        markdown = announcement.body,
                        resolveImage = resolve,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            val button = announcement.button
            if (button != null && announcement.link != null) {
                Button(
                    onClick = { haptics.confirm(); onAction() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = look.accent, contentColor = look.onAccent),
                ) {
                    Text(button, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.height(4.dp))
                TextButton(
                    onClick = onClose,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.announcement_close))
                }
            } else {
                Button(
                    onClick = onClose,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = look.accent, contentColor = look.onAccent),
                ) {
                    Text(stringResource(R.string.announcement_done), fontWeight = FontWeight.Bold)
                }
            }
            if (onStop != null && announcement.show == AnnouncementShow.DAILY) {
                TextButton(
                    onClick = onStop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.announcement_stop))
                }
            }
        }
    }
}

/** A style's colours and mark, all from the theme (CLAUDE.md invariant 1). */
internal data class AnnouncementLook(
    val container: Color,
    val onContainer: Color,
    val accent: Color,
    val onAccent: Color,
    val shape: RoundedPolygon,
    val icon: ImageVector,
    val turns: Boolean,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun announcementLook(style: AnnouncementStyle, scheme: ColorScheme): AnnouncementLook = when (style) {
    AnnouncementStyle.INFO -> AnnouncementLook(
        scheme.primaryContainer, scheme.onPrimaryContainer, scheme.primary, scheme.onPrimary,
        MaterialShapes.SoftBurst, Icons.Rounded.Campaign, turns = false,
    )
    AnnouncementStyle.CELEBRATE -> AnnouncementLook(
        scheme.tertiaryContainer, scheme.onTertiaryContainer, scheme.tertiary, scheme.onTertiary,
        MaterialShapes.VerySunny, Icons.Rounded.Celebration, turns = true,
    )
    AnnouncementStyle.UPDATE -> AnnouncementLook(
        scheme.secondaryContainer, scheme.onSecondaryContainer, scheme.secondary, scheme.onSecondary,
        MaterialShapes.Cookie9Sided, Icons.Rounded.NewReleases, turns = false,
    )
    AnnouncementStyle.WARNING -> AnnouncementLook(
        scheme.errorContainer, scheme.onErrorContainer, scheme.error, scheme.onError,
        MaterialShapes.Gem, Icons.Rounded.Warning, turns = false,
    )
}

/** The line above the title: the day for a dated or yearly entry, "Announcement" otherwise. */
@Composable
private fun kicker(occurrence: AnnouncementOccurrence): String {
    val start = occurrence.start
    return if (start != null && occurrence.announcement.type != AnnouncementType.INSTANT) {
        remember(start) {
            start.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMMM", Locale.getDefault()))
        }
    } else {
        stringResource(R.string.announcement_kicker)
    }
}

@Composable
private fun KickerChip(text: String, look: AnnouncementLook) {
    Surface(
        shape = RoundedCornerShape(100),
        color = look.onContainer.copy(alpha = 0.1f),
        contentColor = look.onContainer,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

/**
 * The style's shape, springing in from small and a little turned, its icon
 * upright on top. A celebration's shape keeps turning, once every twenty
 * seconds; nothing moves when the system has animations off.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SpringingBadge(look: AnnouncementLook) {
    val context = LocalContext.current
    val animate = remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
    }
    val entrance = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(animate) {
        if (animate) entrance.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMediumLow))
    }
    val spin by if (animate && look.turns) {
        rememberInfiniteTransition(label = "announcementBadge").animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(20_000, easing = LinearEasing), RepeatMode.Restart),
            label = "spin",
        )
    } else {
        remember { mutableStateOf(0f) }
    }
    val shape = remember(look.shape) { look.shape.toShape() }

    Box(
        modifier = Modifier
            .size(96.dp)
            .graphicsLayer {
                val progress = entrance.value
                scaleX = 0.4f + 0.6f * progress
                scaleY = 0.4f + 0.6f * progress
                alpha = progress.coerceIn(0f, 1f)
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer { rotationZ = spin + (1f - entrance.value) * -60f }
                .clip(shape)
                .background(look.accent)
        )
        Icon(
            imageVector = look.icon,
            contentDescription = null,
            tint = look.onAccent,
            modifier = Modifier.size(42.dp),
        )
    }
}
