package com.ivor.ivormusic.ui.announcements

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.BuildConfig
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.announcements.AnnouncementOccurrence
import com.ivor.ivormusic.data.announcements.AnnouncementRepository
import com.ivor.ivormusic.data.announcements.AnnouncementShow
import com.ivor.ivormusic.data.announcements.AnnouncementType
import com.ivor.ivormusic.ui.settings.openExternal
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Software Update's Announcements: everything current, including the quiet
 * ones that never open by themselves and the ones already closed, so a note
 * swiped away by accident can be read again. "Check now" fetches at once,
 * which is also how a new entry on `main` is tried without waiting hours.
 *
 * Debug builds list the entries the file's parser left out and why, so a
 * typo in `announcements.md` shows up here rather than as a silent absence.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AnnouncementsSection(localOnly: Boolean) {
    val context = LocalContext.current
    val repository = remember(context) { AnnouncementRepository(context) }
    val scope = rememberCoroutineScope()
    var version by remember { mutableIntStateOf(0) }
    var checking by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<AnnouncementOccurrence?>(null) }

    fun check(force: Boolean) {
        if (localOnly || checking) return
        scope.launch {
            checking = true
            val result = repository.refresh(BuildConfig.GITHUB_REPO, force = force)
            failed = result == AnnouncementRepository.Refresh.FAILED
            checking = false
            version++
        }
    }
    LaunchedEffect(localOnly) { check(force = false) }

    // Read again after every check and every close, so "new" dots clear.
    val current = remember(version) { repository.current(BuildConfig.VERSION_NAME, BuildConfig.DEBUG) }
    val seen = remember(version) { repository.seen() }
    val problems = remember(version) { if (BuildConfig.DEBUG) repository.feed().problems else emptyList() }
    val lastChecked = remember(version) { repository.lastChecked() }

    open?.let { occurrence ->
        val close = {
            // Reading it here counts as reading it: a once-only entry will
            // not open by itself afterwards, and a daily one not again today.
            if (occurrence.announcement.show == AnnouncementShow.DAILY) {
                repository.markShown(occurrence)
            } else {
                repository.markSeen(occurrence)
            }
            open = null
            version++
        }
        AnnouncementSheet(
            occurrence = occurrence,
            resolve = { repository.resolve(BuildConfig.GITHUB_REPO, it) },
            onAction = {
                occurrence.announcement.link?.let { context.openExternal(it) }
                repository.markSeen(occurrence)
                open = null
                version++
            },
            onClose = close,
            onStop = {
                repository.markSeen(occurrence)
                open = null
                version++
            },
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(imageVector = Icons.Rounded.Campaign, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(
                text = stringResource(R.string.announcements_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 1.dp,
        ) {
            Column(modifier = Modifier.padding(8.dp)) {
                when {
                    localOnly -> Note(stringResource(R.string.announcements_local_only))
                    current.isEmpty() -> Note(stringResource(R.string.announcements_empty))
                    else -> current.forEach { occurrence ->
                        AnnouncementRow(occurrence, unread = occurrence.key !in seen) { open = occurrence }
                    }
                }
                if (!localOnly) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp, top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = when {
                                failed -> stringResource(R.string.announcements_check_failed)
                                lastChecked != null -> stringResource(
                                    R.string.announcements_checked,
                                    DateUtils.getRelativeTimeSpanString(
                                        lastChecked.toEpochMilli(),
                                        System.currentTimeMillis(),
                                        DateUtils.MINUTE_IN_MILLIS,
                                    ).toString()
                                )
                                else -> stringResource(R.string.announcements_never_checked)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { check(force = true) }, enabled = !checking) {
                            if (checking) {
                                LoadingIndicator(modifier = Modifier.size(20.dp))
                            } else {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Text(
                                text = stringResource(R.string.announcements_check),
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                }
                // Not translated: it exists only on debug builds.
                if (problems.isNotEmpty()) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "announcements.md (debug)",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.error,
                        )
                        problems.forEach { problem ->
                            Text(
                                text = problem,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AnnouncementRow(occurrence: AnnouncementOccurrence, unread: Boolean, onClick: () -> Unit) {
    val announcement = occurrence.announcement
    val look = announcementLook(announcement.style, MaterialTheme.colorScheme)
    val shape = remember(look.shape) { look.shape.toShape() }
    val start = occurrence.start
    val subtitle = if (start != null && announcement.type != AnnouncementType.INSTANT) {
        remember(start) {
            start.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMMM", Locale.getDefault()))
        }
    } else {
        stringResource(R.string.announcement_kicker)
    }
    val unreadLabel = stringResource(R.string.announcements_unread)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(shape)
                .background(look.container),
            contentAlignment = Alignment.Center,
        ) {
            Icon(look.icon, contentDescription = null, tint = look.onContainer, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = announcement.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (unread) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .semantics { contentDescription = unreadLabel }
            )
        }
    }
}
