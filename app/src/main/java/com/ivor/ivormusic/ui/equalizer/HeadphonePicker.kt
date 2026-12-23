package com.ivor.ivormusic.ui.equalizer

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.equalizer.AutoEqText
import com.ivor.ivormusic.data.equalizer.HeadphoneCatalog
import com.ivor.ivormusic.data.equalizer.HeadphoneEntry
import com.ivor.ivormusic.data.equalizer.HeadphoneProfile
import com.ivor.ivormusic.ui.components.AdaptiveModalSheet
import com.ivor.ivormusic.util.rememberKodaHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Finds the listener's headphones among AutoEq's measurements. Opening it
 * fetches the list; typing stays on the phone. With Bluetooth headphones
 * connected, the search starts out with their name when it matches something.
 * [onChoose] gets null to remove the correction.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun HeadphonePicker(
    current: HeadphoneProfile?,
    deviceName: String,
    onDismiss: () -> Unit,
    onChoose: (HeadphoneProfile?) -> Unit,
) {
    val context = LocalContext.current
    val haptics = rememberKodaHaptics()
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val catalog = remember(context) { HeadphoneCatalog(context) }
    var entries by remember { mutableStateOf<List<HeadphoneEntry>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<HeadphoneEntry>>(emptyList()) }
    var opening by remember { mutableStateOf<HeadphoneEntry?>(null) }
    var message by remember { mutableStateOf<Int?>(null) }
    val list = rememberLazyListState()

    LaunchedEffect(attempt) {
        failed = false
        val loaded = catalog.entries()
        if (loaded == null) { failed = true; return@LaunchedEffect }
        if (query.isEmpty() && withContext(Dispatchers.Default) { HeadphoneCatalog.suggestion(loaded, deviceName) } != null) {
            query = deviceName
        }
        entries = loaded
    }
    LaunchedEffect(entries, query) {
        val all = entries ?: return@LaunchedEffect
        results = withContext(Dispatchers.Default) { HeadphoneCatalog.search(all, query) }
        list.scrollToItem(0)
    }

    AdaptiveModalSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = scheme.background,
        contentColor = scheme.onBackground,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .imePadding()
                .padding(horizontal = 16.dp),
        ) {
            Text(
                stringResource(R.string.eq_picker_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 4.dp),
            )
            Text(
                stringResource(R.string.eq_picker_sub),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 14.dp),
            )
            if (current != null) {
                Surface(shape = RoundedCornerShape(24.dp), color = scheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Headphones, contentDescription = null, tint = scheme.onPrimaryContainer)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            current.name, style = MaterialTheme.typography.titleMedium, color = scheme.onPrimaryContainer,
                            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { haptics.confirm(); onChoose(null) }) {
                            Text(stringResource(R.string.eq_picker_remove), color = scheme.onPrimaryContainer)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            TextField(
                value = query,
                onValueChange = { query = it; message = null },
                singleLine = true,
                placeholder = { Text(stringResource(R.string.eq_picker_search)) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = if (query.isEmpty()) null else {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.eq_picker_clear))
                        }
                    }
                },
                shape = CircleShape,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = scheme.surfaceContainerHigh,
                    unfocusedContainerColor = scheme.surfaceContainerHigh,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                modifier = Modifier.fillMaxWidth(),
            )
            message?.let {
                Text(
                    stringResource(it), style = MaterialTheme.typography.bodyMedium, color = scheme.error,
                    modifier = Modifier.padding(start = 16.dp, top = 10.dp),
                )
            }
            Spacer(Modifier.height(12.dp))

            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    failed -> Centered {
                        Text(
                            stringResource(R.string.eq_picker_offline), textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Spacer(Modifier.height(14.dp))
                        FilledTonalButton(onClick = { attempt++ }) { Text(stringResource(R.string.eq_picker_retry)) }
                    }
                    entries == null -> Centered { LoadingIndicator(Modifier.size(56.dp)) }
                    results.isEmpty() -> Centered {
                        Text(
                            if (query.isBlank()) stringResource(R.string.eq_picker_start, entries.orEmpty().distinctBy { it.name }.size)
                            else stringResource(R.string.eq_picker_none),
                            textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant,
                        )
                    }
                    else -> LazyColumn(
                        state = list,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        contentPadding = PaddingValues(bottom = 12.dp),
                    ) {
                        itemsIndexed(results, key = { _, it -> it.path }) { index, entry ->
                            EntryRow(
                                entry, first = index == 0, last = index == results.lastIndex,
                                opening = opening == entry,
                                onClick = {
                                    if (opening != null) return@EntryRow
                                    opening = entry
                                    message = null
                                    focus.clearFocus()
                                    scope.launch {
                                        val profile = catalog.profile(entry)
                                        opening = null
                                        if (profile != null) { haptics.confirm(); onChoose(profile) }
                                        else { haptics.reject(); message = R.string.eq_picker_failed }
                                    }
                                },
                            )
                        }
                    }
                }
            }
            val pastedName = stringResource(R.string.eq_pasted_name)
            Row(
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.eq_picker_credit),
                    style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).padding(start = 4.dp, end = 12.dp),
                )
                FilledTonalButton(onClick = {
                    val clip = (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip
                    val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                    val profile = AutoEqText.parse(text.take(20_000), pastedName, "")
                    if (profile != null) { haptics.confirm(); onChoose(profile) }
                    else { haptics.reject(); message = R.string.eq_paste_failed }
                }) {
                    Icon(Icons.Rounded.ContentPaste, contentDescription = null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.eq_paste))
                }
            }
        }
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) { content() }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EntryRow(entry: HeadphoneEntry, first: Boolean, last: Boolean, opening: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val top = if (first) 24.dp else 6.dp
    val bottom = if (last) 24.dp else 6.dp
    Surface(
        shape = RoundedCornerShape(top, top, bottom, bottom), color = scheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(top, top, bottom, bottom)).clickable(onClick = onClick),
    ) {
        Row(
            Modifier.heightIn(min = 64.dp).padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(entry.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    stringResource(R.string.eq_headphone_source, entry.source),
                    style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            if (opening) LoadingIndicator(Modifier.size(28.dp))
        }
    }
}
