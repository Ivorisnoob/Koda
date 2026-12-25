package com.ivor.ivormusic.ui.recap

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.ivor.ivormusic.R
import com.ivor.ivormusic.ui.components.AdaptiveModalSheet
import com.ivor.ivormusic.util.rememberKodaHaptics

/**
 * "Your Recap is here": the year's recap announced once, at the turn of the
 * year, with a peek at what is inside it.
 *
 * The top song's cover turns slowly in a pressing's shape, the way the Recap
 * story treats every period as a record; its colour, once extracted, glows
 * behind it. Both ways out are final for the year: the shelf is always there
 * for anyone who puts it off.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecapSplashSheet(
    splash: RecapViewModel.Splash,
    coverColour: Color?,
    onSee: () -> Unit,
    onLater: () -> Unit,
) {
    val haptics = rememberKodaHaptics()
    val scheme = MaterialTheme.colorScheme
    val recap = splash.recap
    val top = recap.topSongs.firstOrNull()

    AdaptiveModalSheet(
        onDismissRequest = onLater,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = scheme.surfaceContainer,
        contentColor = scheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(32.dp),
                color = scheme.primaryContainer,
                contentColor = scheme.onPrimaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    Modifier.padding(horizontal = 24.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    SpinningPressing(
                        thumbnail = top?.thumbnailUrl,
                        glow = coverColour ?: scheme.primary,
                    )
                    Spacer(Modifier.height(20.dp))
                    Text(
                        text = stringResource(R.string.recap_splash_title, splash.year),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics { heading() },
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(
                            if (recap.period.inProgress) R.string.recap_splash_body_so_far else R.string.recap_splash_body
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onPrimaryContainer.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (top != null) {
                    PeekTile(
                        label = stringResource(R.string.recap_splash_top_song),
                        value = top.title,
                        detail = top.artist,
                        modifier = Modifier.weight(1f),
                    )
                }
                PeekTile(
                    label = stringResource(R.string.recap_splash_listened),
                    value = listeningTime(recap.heardMs),
                    detail = pluralStringResource(R.plurals.recap_songs, recap.songCount, recap.songCount),
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(4.dp))
            Button(
                onClick = { haptics.confirm(); onSee() },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
                shape = RoundedCornerShape(20.dp),
            ) {
                Text(stringResource(R.string.recap_splash_see), fontWeight = FontWeight.Bold)
            }
            TextButton(
                onClick = onLater,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.recap_splash_later))
            }
        }
    }
}

/** Whole hours once there are any; minutes for a year that came to less. */
@Composable
private fun listeningTime(heardMs: Long): String {
    val hours = (heardMs / 3_600_000L).toInt()
    return if (hours >= 1) {
        pluralStringResource(R.plurals.recap_hours, hours, hours)
    } else {
        stringResource(R.string.recap_duration_m, (heardMs / 60_000L).toInt())
    }
}

@Composable
private fun PeekTile(label: String, value: String, detail: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = scheme.surfaceContainerHighest,
        modifier = modifier,
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = scheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * The top song's cover in a scalloped pressing, turning once a minute over a
 * soft glow of its own colour. Still when the system has animations off.
 */
@Composable
private fun SpinningPressing(thumbnail: String?, glow: Color) {
    val context = LocalContext.current
    val animate = remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
    }
    val turn by if (animate) {
        rememberInfiniteTransition(label = "pressing").animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(60_000, easing = LinearEasing), RepeatMode.Restart),
            label = "turn",
        )
    } else {
        remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    }
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.size(200.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.radialGradient(listOf(glow.copy(alpha = 0.45f), glow.copy(alpha = 0f))))
        )
        Box(
            Modifier
                .size(164.dp)
                .graphicsLayer { rotationZ = turn }
                .clip(shapeOf(RecapShape.COOKIE12))
                .background(scheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            if (thumbnail != null) {
                AsyncImage(
                    model = thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(56.dp)
                        .graphicsLayer { rotationZ = -turn },
                )
            }
            // The pressing's centre hole, so it reads as a record and not a sticker.
            Box(
                Modifier
                    .size(18.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(scheme.primaryContainer)
            )
        }
    }
}
