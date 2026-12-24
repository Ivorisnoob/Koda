package com.ivor.ivormusic.ui.playerlayout

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.playerlayout.LayoutAction
import com.ivor.ivormusic.data.playerlayout.LayoutBlock
import com.ivor.ivormusic.data.playerlayout.LayoutDrawings
import com.ivor.ivormusic.data.playerlayout.LayoutFont
import com.ivor.ivormusic.data.playerlayout.LayoutPhotos
import com.ivor.ivormusic.data.playerlayout.LayoutSticker
import com.ivor.ivormusic.data.playerlayout.LayoutText
import com.ivor.ivormusic.data.playerlayout.SongWord
import com.ivor.ivormusic.data.playerlayout.hasTwoStates
import com.ivor.ivormusic.ui.components.CatMood
import com.ivor.ivormusic.ui.components.KodaCat
import com.ivor.ivormusic.ui.player.RoleColors
import com.ivor.ivormusic.ui.player.SvgPicture
import com.ivor.ivormusic.ui.player.drawSticker
import com.ivor.ivormusic.ui.player.stickerColors
import com.ivor.ivormusic.ui.player.style
import kotlinx.coroutines.launch

/* What only the user's own pieces ask: which words, which photo, which sticker. */

@Composable
internal fun LayoutSticker.label(): String = stringResource(
    when (this) {
        LayoutSticker.CAT_SLEEPING -> R.string.cpl_sticker_cat_sleeping
        LayoutSticker.CAT_SITTING -> R.string.cpl_sticker_cat_sitting
        LayoutSticker.HEART -> R.string.cpl_shape_heart
        LayoutSticker.STAR -> R.string.cpl_shape_star
        LayoutSticker.SPARKLES -> R.string.cpl_sticker_sparkles
        LayoutSticker.NOTE -> R.string.cpl_sticker_note
        LayoutSticker.VINYL -> R.string.cpl_sticker_vinyl
        LayoutSticker.CASSETTE -> R.string.cpl_sticker_cassette
        LayoutSticker.HEADPHONES -> R.string.cpl_sticker_headphones
        LayoutSticker.BOLT -> R.string.cpl_sticker_bolt
        LayoutSticker.MOON -> R.string.cpl_sticker_moon
        LayoutSticker.CLOUD -> R.string.cpl_sticker_cloud
        LayoutSticker.RAINBOW -> R.string.cpl_sticker_rainbow
        LayoutSticker.SMILE -> R.string.cpl_sticker_smile
        LayoutSticker.FLOWER -> R.string.cpl_shape_flower
    }
)

/**
 * Asks for a picture, copies it in, and hands over its name. A picture that
 * cannot be read says so rather than leaving a tap that did nothing.
 */
@Composable
internal fun rememberPiecePhotoPicker(onPicked: (name: String, aspect: Float) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picked by rememberUpdatedState(onPicked)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val name = LayoutPhotos.add(context, uri, LayoutPhotos.PIECE_SIDE_PX)
            val aspect = name?.let { LayoutPhotos.aspect(context, it) }
            if (name != null && aspect != null) {
                picked(name, aspect)
            } else {
                Toast.makeText(context, R.string.cpl_photo_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }
    return { launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TextPieceSection(block: LayoutBlock, onChange: (LayoutBlock) -> Unit) {
    var editing by remember(block.id) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(22.dp)) {
        ConfigSection(stringResource(R.string.cpl_text_words)) {
            Surface(
                onClick = { editing = true },
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = block.text,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.cpl_text_edit))
                }
            }
        }
        ConfigSection(stringResource(R.string.cpl_text_font)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LayoutFont.entries.forEach { font ->
                    val face = font.style()
                    FilterChip(
                        selected = font == block.font,
                        onClick = { onChange(block.copy(font = font)) },
                        label = {
                            Text(
                                text = stringResource(
                                    when (font) {
                                        LayoutFont.BOLD -> R.string.cpl_font_bold
                                        LayoutFont.CLEAN -> R.string.cpl_font_clean
                                        LayoutFont.SERIF -> R.string.cpl_font_serif
                                        LayoutFont.TYPEWRITER -> R.string.cpl_font_typewriter
                                        LayoutFont.HANDWRITTEN -> R.string.cpl_font_handwritten
                                    }
                                ),
                                fontFamily = face.fontFamily,
                                fontWeight = face.fontWeight
                            )
                        }
                    )
                }
            }
        }
        ConfigNote(stringResource(R.string.cpl_text_note))
    }
    if (editing) {
        TextPieceDialog(
            text = block.text,
            onDone = {
                editing = false
                onChange(block.copy(text = it))
            },
            onDismiss = { editing = false }
        )
    }
}

/** The words, with chips that drop the song's own in where the cursor is. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TextPieceDialog(text: String, onDone: (String) -> Unit, onDismiss: () -> Unit) {
    // Selected whole, so typing replaces the sample.
    var value by remember { mutableStateOf(TextFieldValue(text, TextRange(0, text.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(32.dp),
        title = { Text(stringResource(R.string.cpl_text_edit)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = value,
                    onValueChange = { if (it.text.length <= LayoutText.MAX_LENGTH) value = it },
                    label = { Text(stringResource(R.string.cpl_text_words)) },
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth().focusRequester(focus)
                )
                Text(
                    text = stringResource(R.string.cpl_text_insert),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SongWord.entries.forEach { word ->
                        AssistChip(
                            onClick = {
                                val at = value.selection
                                val updated = value.text.replaceRange(at.min, at.max, word.token)
                                if (updated.length <= LayoutText.MAX_LENGTH) {
                                    value = TextFieldValue(updated, TextRange(at.min + word.token.length))
                                }
                            },
                            label = {
                                Text(
                                    stringResource(
                                        when (word) {
                                            SongWord.TITLE -> R.string.cpl_word_title
                                            SongWord.ARTIST -> R.string.cpl_word_artist
                                            SongWord.ALBUM -> R.string.cpl_word_album
                                        }
                                    )
                                )
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onDone(value.text.trim()) }, enabled = value.text.isNotBlank()) {
                Text(stringResource(R.string.cpl_done))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        }
    )
}

@Composable
internal fun PhotoPieceSection(block: LayoutBlock, onChange: (LayoutBlock) -> Unit) {
    val choose = rememberPiecePhotoPicker { name, _ -> onChange(block.copy(photo = name)) }
    FilledTonalButton(onClick = choose) {
        Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(20.dp))
        Text(
            text = stringResource(if (block.photo == null) R.string.cpl_photo_choose else R.string.cpl_bg_change_photo),
            modifier = Modifier.padding(start = 8.dp)
        )
    }
}

/** Asks for an SVG file, and says why when it cannot be used. */
@Composable
internal fun rememberSvgPicker(onPicked: (LayoutDrawings.Added.Drawing) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picked by rememberUpdatedState(onPicked)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            when (val added = LayoutDrawings.add(context, uri)) {
                is LayoutDrawings.Added.Drawing -> picked(added)
                LayoutDrawings.Added.TooLarge ->
                    Toast.makeText(context, R.string.cpl_svg_too_large, Toast.LENGTH_LONG).show()
                LayoutDrawings.Added.Unreadable ->
                    Toast.makeText(context, R.string.cpl_svg_failed, Toast.LENGTH_LONG).show()
            }
        }
    }
    return { launcher.launch(SVG_TYPES) }
}

/** What file apps call an SVG; some know only that it is XML, or nothing at all. */
private val SVG_TYPES = arrayOf("image/svg+xml", "text/xml", "application/xml", "application/octet-stream")

@Composable
internal fun SvgPieceSection(block: LayoutBlock, onChange: (LayoutBlock) -> Unit) {
    val choose = rememberSvgPicker { onChange(block.copy(svg = it.name, tinted = it.oneColor)) }
    Column(verticalArrangement = Arrangement.spacedBy(22.dp)) {
        FilledTonalButton(onClick = choose) {
            Icon(Icons.Rounded.Draw, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(
                text = stringResource(if (block.svg == null) R.string.cpl_svg_choose else R.string.cpl_svg_change),
                modifier = Modifier.padding(start = 8.dp)
            )
        }
        ConfigSection(stringResource(R.string.cpl_svg_colors)) {
            ChoiceChips(
                options = listOf(false, true),
                selected = block.tinted,
                label = { stringResource(if (it) R.string.cpl_svg_one_color else R.string.cpl_svg_own_colors) },
                onSelect = { onChange(block.copy(tinted = it)) }
            )
        }
    }
}

/** The drawing to swap to while the piece's job is on, for a job that has an on. */
@Composable
internal fun SecondSvgSection(block: LayoutBlock, onChange: (LayoutBlock) -> Unit) {
    if (!block.action.hasTwoStates) {
        ConfigNote(stringResource(R.string.cpl_svg_second_hint))
        return
    }
    val scheme = MaterialTheme.colorScheme
    val choose = rememberSvgPicker { onChange(block.copy(svgOn = it.name)) }
    val second = block.svgOn
    ConfigSection(
        stringResource(
            if (block.action == LayoutAction.PLAY_PAUSE) R.string.cpl_svg_while_playing else R.string.cpl_svg_while_on
        )
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (second != null) {
                Box(
                    Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(scheme.surfaceContainerHighest)
                        .padding(10.dp)
                ) {
                    SvgPicture(second, tint = scheme.primary.takeIf { block.tinted }, modifier = Modifier.fillMaxSize())
                }
            }
            FilledTonalButton(onClick = choose) {
                Text(stringResource(if (second == null) R.string.cpl_svg_add_second else R.string.cpl_svg_change))
            }
            if (second != null) {
                TextButton(onClick = { onChange(block.copy(svgOn = null)) }) {
                    Text(stringResource(R.string.cpl_remove))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StickerSection(block: LayoutBlock, onChange: (LayoutBlock) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val colors = stickerColors(
        RoleColors(scheme.primary, scheme.onPrimary, scheme.primaryContainer, scheme.onPrimaryContainer)
    )
    ConfigSection(stringResource(R.string.cpl_block_sticker)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LayoutSticker.entries.forEach { sticker ->
                val name = sticker.label()
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (sticker == block.sticker) scheme.secondaryContainer else scheme.surfaceContainerHigh
                        )
                        .clickable(role = Role.RadioButton) { onChange(block.copy(sticker = sticker)) }
                        .semantics { contentDescription = name }
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (sticker.isCat) {
                        KodaCat(
                            mood = if (sticker == LayoutSticker.CAT_SLEEPING) CatMood.Sleeping else CatMood.Puzzled,
                            height = 35.dp,
                            live = false
                        )
                    } else {
                        Canvas(Modifier.fillMaxSize()) { drawSticker(sticker, colors) }
                    }
                }
            }
        }
    }
}
