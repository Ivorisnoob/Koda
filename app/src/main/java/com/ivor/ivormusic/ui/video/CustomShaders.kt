package com.ivor.ivormusic.ui.video

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.CustomShaderText
import com.ivor.ivormusic.data.CustomVideoShader
import com.ivor.ivormusic.data.ShaderLayer
import com.ivor.ivormusic.data.VideoShaderCustomization
import com.ivor.ivormusic.data.VideoShaderPreset
import com.ivor.ivormusic.service.VideoShaderValidator
import com.ivor.ivormusic.ui.components.AdaptiveModalSheet
import com.ivor.ivormusic.ui.components.SegmentedColumn
import com.ivor.ivormusic.ui.settings.SettingsRow
import com.ivor.ivormusic.util.KLog
import com.ivor.ivormusic.util.KodaHaptics
import com.ivor.ivormusic.util.rememberKodaHaptics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What a custom shader is called on screen: "Custom" for the unnamed one of an older install. */
@Composable
internal fun CustomVideoShader.displayName(): String =
    name.ifBlank { stringResource(R.string.vsp_preset_custom) }

/** A layer's name: the look's own, or the custom shader's. */
@Composable
internal fun VideoShaderCustomization.layerName(layer: ShaderLayer): String =
    customShader(layer.customId)?.displayName() ?: stringResource(layer.preset.titleRes)

/** One shader being written. Lives above the sheet, so turning the phone keeps the text. */
@Stable
internal class ShaderEditorState(
    val id: String,
    /** Not in the list yet: leaving it as it was opened adds nothing. */
    val fresh: Boolean,
    /** The text it opened with. */
    val openedText: String,
    name: String,
    text: String = openedText,
    /** The driver's complaint, blank when it gave no reason; null when there is none to show. */
    problem: String? = null
) {
    var name by mutableStateOf(name)
    var text by mutableStateOf(text)
    var problem by mutableStateOf(problem)
    var checking by mutableStateOf(false)
    var tooLong by mutableStateOf(false)

    fun type(next: String) {
        // Text copied out of a chat carries its name with it.
        val pasted = next.takeIf {
            CustomShaderText.hasHeader(it) && !CustomShaderText.hasHeader(text)
        }?.let(CustomShaderText::parse)
        val source = pasted?.source ?: next
        tooLong = source.length > CustomVideoShader.MAX_SOURCE_LENGTH && source.length > text.length
        if (tooLong) return
        pasted?.name?.let { name = it }
        if (source != text) problem = null
        text = source
    }

    companion object {
        val Saver: Saver<ShaderEditorState?, Any> = listSaver(
            save = { state ->
                if (state == null) emptyList()
                else listOf(state.id, state.fresh, state.openedText, state.name, state.text)
            },
            restore = { saved ->
                if (saved.isEmpty()) null
                else ShaderEditorState(
                    id = saved[0] as String,
                    fresh = saved[1] as Boolean,
                    openedText = saved[2] as String,
                    name = saved[3] as String,
                    text = saved[4] as String
                )
            }
        )
    }
}

/**
 * Everything that can be done to a custom shader, shared by the Video shaders
 * page and the player's panel. Made by [rememberCustomShaderActions]; what it
 * opens is drawn by [CustomShaderDialogs], which the same host has to call.
 *
 * A shader is compiled on this phone before it goes on the picture, every time
 * and not only when it is saved: a backup brings shaders another phone built.
 */
@Stable
internal class CustomShaderActions(
    private val context: Context,
    private val scope: CoroutineScope,
    private val haptics: KodaHaptics,
    private val latest: () -> VideoShaderCustomization,
    private val store: (VideoShaderCustomization) -> Unit,
    editorState: MutableState<ShaderEditorState?>,
    managingState: MutableState<Boolean>,
    exportState: MutableState<String?>
) {
    var editor by editorState
        private set
    var managing by managingState
    var renaming by mutableStateOf<String?>(null)
    var deleting by mutableStateOf<String?>(null)
    var notice by mutableStateOf<ShaderNotice?>(null)

    /** The shader a chosen file is waiting for. */
    private var exporting by exportState

    internal var launchImport: () -> Unit = {}
    internal var launchExport: (String) -> Unit = {}

    private var applying: Job? = null

    private fun nameOf(shader: CustomVideoShader) =
        shader.name.ifBlank { context.getString(R.string.vsp_preset_custom) }

    private fun freeName(wanted: String) =
        CustomVideoShader.uniqueName(wanted, latest().customShaders.map(::nameOf))

    private suspend fun problemWith(source: String): String? =
        withContext(Dispatchers.Default) { VideoShaderValidator.check(source) }

    /** False, having said so, when there is no room for one more. */
    private fun hasRoom(): Boolean {
        if (latest().customShaders.size < CustomVideoShader.MAX_COUNT) return true
        haptics.reject()
        notice = ShaderNotice.FULL
        return false
    }

    /**
     * Store [change] once every custom shader it puts on the picture has built
     * here. One that does not opens in the editor with the driver's reason, and
     * the picture stays as it was.
     */
    fun apply(change: (VideoShaderCustomization) -> VideoShaderCustomization) {
        applying?.cancel()
        val before = latest()
        val wanted = change(before)
        val drawn = before.layers.mapTo(HashSet()) { it.key }
        val added = wanted.layers.filter { it.customId != null && it.key !in drawn }
        if (added.isEmpty()) {
            store(wanted)
            return
        }
        applying = scope.launch {
            added.forEach { layer ->
                val shader = wanted.customShader(layer.customId) ?: return@forEach
                val problem = problemWith(shader.source) ?: return@forEach
                haptics.reject()
                editor = ShaderEditorState(
                    id = shader.id,
                    fresh = false,
                    openedText = shader.source,
                    name = nameOf(shader),
                    problem = problem
                )
                return@launch
            }
            store(change(latest()))
        }
    }

    /** A tap: the shader alone, or its editor while it has never compiled. */
    fun use(shader: CustomVideoShader) {
        val settings = latest()
        val layer = ShaderLayer.custom(shader.id)
        when {
            !shader.isUsable -> edit(shader)
            settings.isCombined || settings.layers.none { it.key == layer.key } -> {
                haptics.confirm()
                apply { it.withOnly(layer) }
            }
        }
    }

    /** Touch and hold: on top of the stack, or off it. */
    fun toggle(shader: CustomVideoShader) {
        val layer = ShaderLayer.custom(shader.id)
        if (!shader.isUsable || !latest().canAdd(layer)) {
            haptics.reject()
            return
        }
        haptics.longPress()
        apply { it.withToggled(layer) }
    }

    fun create() {
        if (!hasRoom()) return
        editor = ShaderEditorState(
            id = CustomVideoShader.newId(),
            fresh = true,
            openedText = VideoShaderCustomization.DEFAULT_CUSTOM_SHADER,
            name = freeName(context.getString(R.string.vs_custom_default_name))
        )
    }

    fun edit(shader: CustomVideoShader) {
        val state = ShaderEditorState(
            id = shader.id,
            fresh = false,
            openedText = shader.latestText,
            name = nameOf(shader)
        )
        editor = state
        // Text that has not built opens saying why.
        scope.launch {
            val problem = problemWith(state.openedText) ?: return@launch
            if (state.text == state.openedText) state.problem = problem
        }
    }

    /**
     * Compile what is in the editor and keep it: as the shader when it builds,
     * as its draft with the reason on show when it does not.
     */
    fun save(state: ShaderEditorState, use: Boolean) {
        if (state.checking || state.text.isBlank()) return
        val text = state.text
        state.checking = true
        scope.launch {
            val problem = try {
                problemWith(text)
            } finally {
                state.checking = false
            }
            val settings = latest()
            val name = storedName(state)
            if (problem == null) {
                val saved = settings.withShader(CustomVideoShader(state.id, name, text))
                haptics.confirm()
                store(if (use) saved.withOnly(ShaderLayer.custom(state.id)) else saved)
                if (editor === state) editor = null
            } else {
                val old = settings.customShader(state.id) ?: CustomVideoShader(state.id, name, "")
                haptics.reject()
                store(settings.withShader(old.copy(name = name, draft = text.takeIf { it != old.source })))
                if (state.text == text) state.problem = problem
            }
        }
    }

    /** Leave the editor. Whatever was typed stays as a draft; an untouched new shader leaves nothing. */
    fun closeEditor() {
        keepTyped()
        editor = null
    }

    fun keepTyped() {
        val state = editor ?: return
        val settings = latest()
        val old = settings.customShader(state.id)
        val text = state.text
        val kept = when {
            old == null && (text.isBlank() || text == state.openedText) -> return
            old == null -> CustomVideoShader(state.id, storedName(state), "", draft = text)
            // Opened on the working text and left alone: a draft it has stays.
            text.isBlank() || text == state.openedText -> old.copy(name = storedName(state))
            else -> old.copy(name = storedName(state), draft = text.takeIf { it != old.source })
        }
        if (kept != old) store(settings.withShader(kept))
    }

    /** Back to the text that works. */
    fun discardEdits(state: ShaderEditorState) {
        val settings = latest()
        val old = settings.customShader(state.id)?.takeIf { it.isUsable } ?: return
        haptics.confirm()
        if (old.draft != null) store(settings.withShader(old.copy(draft = null)))
        state.text = old.source
        state.problem = null
        state.tooLong = false
    }

    /** The name in the editor, or what it was called when that was cleared. */
    private fun storedName(state: ShaderEditorState): String {
        val typed = CustomVideoShader.cleanName(state.name)
        val old = latest().customShader(state.id)
            ?: return typed.ifEmpty { freeName(context.getString(R.string.vs_custom_default_name)) }
        // Left alone, an unnamed one stays unnamed and goes on following the language.
        return if (typed.isEmpty() || typed == nameOf(old)) old.name else typed
    }

    fun rename(shader: CustomVideoShader, name: String) {
        val clean = CustomVideoShader.cleanName(name)
        if (clean.isEmpty()) return
        haptics.confirm()
        val settings = latest()
        settings.customShader(shader.id)?.let { store(settings.withShader(it.copy(name = clean))) }
    }

    fun duplicate(shader: CustomVideoShader) {
        if (!hasRoom()) return
        haptics.confirm()
        val settings = latest()
        store(
            settings.withShader(
                shader.copy(id = CustomVideoShader.newId(), name = freeName(nameOf(shader)))
            )
        )
    }

    fun delete(shader: CustomVideoShader) {
        haptics.confirm()
        store(latest().withoutShader(shader.id))
    }

    fun share(shader: CustomVideoShader) {
        val name = nameOf(shader)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, CustomShaderText.format(name, textToGive(shader)))
            putExtra(Intent.EXTRA_SUBJECT, name)
        }
        try {
            context.startActivity(
                Intent.createChooser(send, name).addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION)
            )
        } catch (e: RuntimeException) {
            KLog.w(TAG, "Could not share a shader: ${e.message}")
        }
    }

    /** The version that works, or the draft of one that never has. */
    private fun textToGive(shader: CustomVideoShader) = shader.source.ifBlank { shader.latestText }

    fun export(shader: CustomVideoShader) {
        exporting = shader.id
        try {
            launchExport(CustomShaderText.fileName(nameOf(shader)))
        } catch (e: ActivityNotFoundException) {
            toast(R.string.vs_custom_export_failed)
        }
    }

    fun exportTo(uri: Uri?) {
        val shader = latest().customShader(exporting)
        exporting = null
        if (uri == null || shader == null) return
        val text = CustomShaderText.format(nameOf(shader), textToGive(shader))
        scope.launch {
            val written = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openOutputStream(uri, "wt")?.use {
                        it.write(text.toByteArray(Charsets.UTF_8))
                    } != null
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    KLog.w(TAG, "Could not write a shader: ${e.message}")
                    false
                }
            }
            toast(if (written) R.string.vs_custom_exported else R.string.vs_custom_export_failed)
        }
    }

    fun pickFile() {
        if (!hasRoom()) return
        try {
            launchImport()
        } catch (e: ActivityNotFoundException) {
            notice = ShaderNotice.UNREADABLE
        }
    }

    /**
     * Take a shader in from a file. It joins the list whether or not it builds
     * and never the picture: it opens in the editor, where a reason it did not
     * build is on show and using it is one more tap.
     */
    fun importFrom(uri: Uri?) {
        if (uri == null) return
        scope.launch {
            when (val found = withContext(Dispatchers.IO) { readShaderFile(context, uri) }) {
                null -> refuse(ShaderNotice.UNREADABLE)
                CustomShaderText.Import.NotText -> refuse(ShaderNotice.NOT_TEXT)
                CustomShaderText.Import.TooLarge -> refuse(ShaderNotice.TOO_LARGE)
                is CustomShaderText.Import.Shader -> {
                    val problem = problemWith(found.source)
                    if (!hasRoom()) return@launch
                    val shader = CustomVideoShader(
                        id = CustomVideoShader.newId(),
                        name = freeName(found.name ?: context.getString(R.string.vs_custom_default_name)),
                        source = if (problem == null) found.source else "",
                        draft = if (problem == null) null else found.source
                    )
                    if (problem == null) haptics.confirm() else haptics.reject()
                    store(latest().withShader(shader))
                    editor = ShaderEditorState(
                        id = shader.id,
                        fresh = false,
                        openedText = found.source,
                        name = shader.name,
                        problem = problem
                    )
                }
            }
        }
    }

    private fun refuse(why: ShaderNotice) {
        haptics.reject()
        notice = why
    }

    private fun toast(@StringRes text: Int) =
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
}

/** Why something asked for did not happen. */
internal enum class ShaderNotice { FULL, UNREADABLE, NOT_TEXT, TOO_LARGE }

private const val TAG = "CustomShaders"

/** What [uri] holds, or null when it cannot be opened. Blocking. */
private fun readShaderFile(context: Context, uri: Uri): CustomShaderText.Import? = try {
    val name = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull() ?: uri.lastPathSegment
    context.contentResolver.openInputStream(uri)?.use { input ->
        // One byte past the limit is enough to know, however large the file is.
        val buffer = ByteArray(CustomShaderText.MAX_FILE_BYTES + 1)
        var size = 0
        while (size < buffer.size) {
            val read = input.read(buffer, size, buffer.size - size)
            if (read < 0) break
            size += read
        }
        CustomShaderText.parseFile(buffer.copyOf(size), name)
    }
} catch (e: Exception) {
    // Whatever the app that owns the file throws at us.
    KLog.w(TAG, "Could not read a shader file: ${e.message}")
    null
}

// Koda opens these itself, so the video behind them must not take it for the
// user leaving and shrink into picture-in-picture (Android 11 and older).
private class PickShaderFile : ActivityResultContracts.OpenDocument() {
    override fun createIntent(context: Context, input: Array<String>): Intent =
        super.createIntent(context, input).addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION)
}

// Not text/plain, which makes the file picker add ".txt" to the name.
private class SaveShaderFile : ActivityResultContracts.CreateDocument("application/octet-stream") {
    override fun createIntent(context: Context, input: String): Intent =
        super.createIntent(context, input).addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION)
}

/** See [CustomShaderActions]. [onChange] stores what it is given. */
@Composable
internal fun rememberCustomShaderActions(
    settings: VideoShaderCustomization,
    onChange: (VideoShaderCustomization) -> Unit
): CustomShaderActions {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberKodaHaptics()
    val latest by rememberUpdatedState(settings)
    val store by rememberUpdatedState(onChange)
    val editor = rememberSaveable(stateSaver = ShaderEditorState.Saver) {
        mutableStateOf<ShaderEditorState?>(null)
    }
    val managing = rememberSaveable { mutableStateOf(false) }
    val exporting = rememberSaveable { mutableStateOf<String?>(null) }
    val actions = remember(context, scope, haptics) {
        CustomShaderActions(context, scope, haptics, { latest }, { store(it) }, editor, managing, exporting)
    }
    val importer = rememberLauncherForActivityResult(remember { PickShaderFile() }, actions::importFrom)
    val exporter = rememberLauncherForActivityResult(remember { SaveShaderFile() }, actions::exportTo)
    // Any type: no system knows .glsl, and most files with one report nothing useful.
    actions.launchImport = { importer.launch(arrayOf("*/*")) }
    actions.launchExport = { exporter.launch(it) }
    return actions
}

/** Whatever [actions] has open: the editor, the list, a question. */
@Composable
internal fun CustomShaderDialogs(settings: VideoShaderCustomization, actions: CustomShaderActions) {
    // Closing the player or the page under the editor keeps the text as well.
    DisposableEffect(actions) {
        onDispose { actions.keepTyped() }
    }

    val editor = actions.editor
    if (editor != null) {
        key(editor) { ShaderEditorSheet(settings, editor, actions) }
    } else if (actions.managing) {
        ManageShadersSheet(settings, actions)
    }

    settings.customShader(actions.renaming)?.let { shader ->
        val current = shader.displayName()
        var name by rememberSaveable(shader.id) { mutableStateOf(current) }
        AlertDialog(
            onDismissRequest = { actions.renaming = null },
            title = { Text(stringResource(R.string.vs_custom_rename_title)) },
            text = {
                ShaderNameField(name = name, onName = { name = it })
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        actions.rename(shader, name)
                        actions.renaming = null
                    },
                    enabled = CustomVideoShader.cleanName(name).isNotEmpty()
                ) {
                    Text(stringResource(R.string.action_rename))
                }
            },
            dismissButton = {
                TextButton(onClick = { actions.renaming = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    settings.customShader(actions.deleting)?.let { shader ->
        val looks = settings.looksUsing(shader.id)
        AlertDialog(
            onDismissRequest = { actions.deleting = null },
            title = { Text(stringResource(R.string.vs_delete_look_title, shader.displayName())) },
            text = if (looks > 0) {
                { Text(pluralStringResource(R.plurals.vs_custom_delete_looks, looks, looks)) }
            } else {
                null
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        actions.delete(shader)
                        actions.deleting = null
                    }
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { actions.deleting = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    actions.notice?.let { notice ->
        AlertDialog(
            onDismissRequest = { actions.notice = null },
            title = {
                Text(
                    stringResource(
                        if (notice == ShaderNotice.FULL) {
                            R.string.vs_custom_full_title
                        } else {
                            R.string.vs_custom_import_failed
                        }
                    )
                )
            },
            text = {
                Text(
                    when (notice) {
                        ShaderNotice.FULL ->
                            stringResource(R.string.vs_custom_full, CustomVideoShader.MAX_COUNT)
                        ShaderNotice.UNREADABLE -> stringResource(R.string.vs_custom_import_unreadable)
                        ShaderNotice.NOT_TEXT -> stringResource(R.string.vs_custom_import_not_text)
                        ShaderNotice.TOO_LARGE ->
                            stringResource(R.string.vs_custom_too_long, CustomVideoShader.MAX_SOURCE_LENGTH)
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = { actions.notice = null }) {
                    Text(stringResource(R.string.action_got_it))
                }
            }
        )
    }
}

@Composable
private fun ShaderNameField(name: String, onName: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = name,
        onValueChange = { next ->
            // Refused rather than cut, which could split a character; one
            // already too long can still be shortened.
            if (next.length <= CustomVideoShader.MAX_NAME_LENGTH || next.length < name.length) onName(next)
        },
        label = { Text(stringResource(R.string.vs_save_look_name)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        shape = RoundedCornerShape(20.dp),
        modifier = modifier.fillMaxWidth()
    )
}

/** Every custom shader with its menu, then the two ways to get another. */
@Composable
internal fun CustomShaderRows(settings: VideoShaderCustomization, actions: CustomShaderActions) {
    settings.customShaders.forEach { shader ->
        key(shader.id) { CustomShaderRow(settings, shader, actions) }
    }
    SettingsRow(
        icon = Icons.Rounded.Add,
        title = stringResource(R.string.vs_custom_new),
        subtitle = stringResource(R.string.vs_custom_new_sub),
        onClick = actions::create
    )
    SettingsRow(
        icon = Icons.Rounded.FileDownload,
        title = stringResource(R.string.vs_custom_import),
        subtitle = stringResource(R.string.vs_custom_import_sub),
        onClick = actions::pickFile
    )
}

/** A tap uses the shader, touch and hold stacks it, and the menu holds the rest. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CustomShaderRow(
    settings: VideoShaderCustomization,
    shader: CustomVideoShader,
    actions: CustomShaderActions
) {
    val position = settings.layers.indexOfFirst { it.customId == shader.id }
    val selected = position >= 0
    var menuOpen by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .semantics { this.selected = selected }
            .combinedClickable(
                onClick = { actions.use(shader) },
                onLongClick = { actions.toggle(shader) },
                onLongClickLabel = stringResource(
                    if (selected) R.string.vs_layer_remove else R.string.vs_layer_add
                )
            )
            .padding(start = 16.dp, top = 12.dp, end = 4.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(if (selected) scheme.primary else scheme.secondaryContainer),
            contentAlignment = Alignment.Center
        ) {
            val glyph = if (selected) scheme.onPrimary else scheme.onSecondaryContainer
            if (selected && settings.isCombined) {
                Text(
                    text = (position + 1).toString(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = glyph
                )
            } else {
                Icon(
                    imageVector = shader.icon,
                    contentDescription = null,
                    tint = glyph,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = shader.displayName(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(
                    when {
                        !shader.isUsable -> R.string.vs_custom_draft
                        shader.draft != null -> R.string.vs_custom_edited
                        selected -> R.string.vs_custom_on
                        else -> R.string.vs_custom_ready
                    }
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = if (selected) scheme.primary else scheme.onSurfaceVariant
            )
        }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = stringResource(R.string.cd_more_options),
                    tint = scheme.onSurfaceVariant
                )
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                @Composable
                fun Item(@StringRes label: Int, icon: ImageVector, onClick: () -> Unit) {
                    DropdownMenuItem(
                        text = { Text(stringResource(label)) },
                        leadingIcon = { Icon(icon, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onClick()
                        }
                    )
                }
                Item(R.string.action_edit, Icons.Rounded.Edit) { actions.edit(shader) }
                Item(R.string.action_rename, Icons.Rounded.DriveFileRenameOutline) { actions.renaming = shader.id }
                Item(R.string.vs_custom_duplicate, Icons.Rounded.ContentCopy) { actions.duplicate(shader) }
                Item(R.string.action_share, Icons.Rounded.Share) { actions.share(shader) }
                Item(R.string.vs_custom_export, Icons.Rounded.SaveAlt) { actions.export(shader) }
                Item(R.string.action_delete, Icons.Rounded.Delete) { actions.deleting = shader.id }
            }
        }
    }
}

/** A finished shader, or one still being written. */
internal val CustomVideoShader.icon: ImageVector
    get() = if (isUsable) Icons.Rounded.Code else Icons.Rounded.EditNote

/** The list, reached from the player's panel, where the settings page is out of reach. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManageShadersSheet(settings: VideoShaderCustomization, actions: CustomShaderActions) {
    AdaptiveModalSheet(
        onDismissRequest = { actions.managing = false },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.sp_video_shaders_custom),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            Text(
                text = stringResource(R.string.vs_custom_sub),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            SegmentedColumn(
                modifier = Modifier.fillMaxWidth(),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
            ) {
                CustomShaderRows(settings, actions)
            }
        }
    }
}

/**
 * Writing a shader: its name, an example to start a new one from, the code,
 * and what the driver said about it.
 *
 * Saving compiles it off-screen first ([VideoShaderValidator]), because a
 * shader that fails inside the player only shows as a video that did not
 * change. Leaving in any other way keeps the text as a draft.
 */
@OptIn(
    ExperimentalLayoutApi::class,
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class
)
@Composable
private fun ShaderEditorSheet(
    settings: VideoShaderCustomization,
    state: ShaderEditorState,
    actions: CustomShaderActions
) {
    val haptics = rememberKodaHaptics()
    val stored = settings.customShader(state.id)
    val inUse = settings.layers.any { it.customId == state.id }
    val changed = stored == null || state.text != stored.source || stored.draft != null ||
        CustomVideoShader.cleanName(state.name) != stored.displayName()
    val canSave = state.text.isNotBlank() && !state.checking

    AdaptiveModalSheet(
        onDismissRequest = actions::closeEditor,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(if (state.fresh) R.string.vs_custom_new else R.string.vs_custom_edit_title),
                style = MaterialTheme.typography.titleLarge
            )
            ShaderNameField(name = state.name, onName = { state.name = it })

            if (state.fresh) {
                // An example replaces the text, so they rest once it is the user's own.
                val untouched = state.text.isBlank() || state.text == state.openedText ||
                    VideoShaderCustomization.STARTER_TEMPLATES.any { it.source == state.text }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.sp_video_shaders_custom_template),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    // Wrapping rather than scrolling sideways, so no example is off the edge.
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VideoShaderCustomization.STARTER_TEMPLATES.forEach { template ->
                            AssistChip(
                                onClick = {
                                    haptics.subtle()
                                    state.type(template.source)
                                },
                                enabled = untouched,
                                label = {
                                    Text(
                                        text = stringResource(template.titleRes),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = state.text,
                onValueChange = {
                    state.type(it)
                    if (state.tooLong) haptics.reject()
                },
                label = { Text(stringResource(R.string.sp_video_shaders_custom_field)) },
                isError = state.tooLong,
                supportingText = if (state.tooLong) {
                    { Text(stringResource(R.string.vs_custom_too_long, CustomVideoShader.MAX_SOURCE_LENGTH)) }
                } else {
                    null
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 160.dp, max = 340.dp),
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                // Code: a keyboard that capitalises or corrects it breaks it.
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false
                ),
                shape = RoundedCornerShape(20.dp)
            )

            Text(
                text = stringResource(R.string.sp_video_shaders_custom_guide) + " " +
                    stringResource(R.string.vs_custom_guide_strength),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // The last reason stays readable while the panel folds away.
            var shownProblem by remember { mutableStateOf("") }
            LaunchedEffect(state.problem) { state.problem?.let { shownProblem = it } }
            AnimatedVisibility(visible = state.problem != null) {
                ShaderProblem(log = state.problem ?: shownProblem)
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
            ) {
                if (stored != null && stored.isUsable && state.text != stored.source) {
                    TextButton(onClick = { actions.discardEdits(state) }, enabled = !state.checking) {
                        Text(stringResource(R.string.vs_custom_discard))
                    }
                }
                // One button while it is on the picture: saving it is using it.
                if (!inUse) {
                    TextButton(
                        onClick = { actions.save(state, use = false) },
                        enabled = canSave && changed
                    ) {
                        Text(stringResource(R.string.action_save))
                    }
                }
                Button(
                    onClick = { actions.save(state, use = !inUse) },
                    enabled = canSave && (changed || !inUse)
                ) {
                    if (state.checking) {
                        LoadingIndicator(
                            modifier = Modifier.size(18.dp),
                            color = LocalContentColor.current
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(if (inUse) R.string.action_save else R.string.vs_custom_save_use))
                }
            }
        }
    }
}

/** The driver's own words, which name the line. */
@Composable
private fun ShaderProblem(log: String) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.sp_video_shaders_custom_error),
                    style = MaterialTheme.typography.labelLarge
                )
            }
            Text(
                text = stringResource(R.string.vs_custom_kept),
                style = MaterialTheme.typography.bodySmall
            )
            if (log.isNotBlank()) {
                Text(
                    // Some drivers repeat one mistake for every line after it.
                    text = log.take(MAX_LOG_SHOWN),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                )
            }
        }
    }
}

private const val MAX_LOG_SHOWN = 2000
