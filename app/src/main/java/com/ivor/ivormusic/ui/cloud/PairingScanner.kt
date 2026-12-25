package com.ivor.ivormusic.ui.cloud

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Matrix
import android.net.Uri
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.ThemePreferences
import com.ivor.ivormusic.ui.theme.kodaColorScheme
import com.ivor.ivormusic.util.rememberKodaHaptics
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** What a pairing QR code holds (koda-cloud pairing.md, "Starting"). */
private const val PAIRING_LINK = "koda-cloud://pair?"

/** Whether this phone has a camera to scan with; without one, the code is typed. */
fun canScanPairingCodes(context: android.content.Context): Boolean =
    context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)

/**
 * The camera across the whole screen, looking for another device's pairing QR
 * code. Koda's frame hunts around the middle; when a code is read it springs
 * onto the code itself and fills, the phone confirms with a tap, and [onFound]
 * gets the link a moment later, so the catch is seen. Always dark, in the app's
 * own palette, as a camera is: the frame and hints read over any picture.
 */
@Composable
fun PairingScanScreen(
    onFound: (String) -> Unit,
    onTypeInstead: () -> Unit,
    onClose: () -> Unit,
    /** Which codes are the ones looked for; any other is passed over. */
    accepts: (String) -> Boolean = { it.startsWith(PAIRING_LINK) },
    @StringRes hint: Int = R.string.cloud_scan_hint,
    @StringRes insteadLabel: Int = R.string.cloud_type_code,
    @StringRes refusedBody: Int = R.string.cloud_camera_refused_body,
) {
    val context = LocalContext.current
    val prefs = remember(context) { ThemePreferences(context) }
    val palette by prefs.colorPalette.collectAsState()
    val style by prefs.paletteStyle.collectAsState()
    val amoled by prefs.amoledTheme.collectAsState()
    val configuration = LocalConfiguration.current
    val scheme = remember(context, configuration, palette, style, amoled) {
        kodaColorScheme(context, darkTheme = true, colorPalette = palette, amoledDark = amoled, paletteStyle = style)
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
            CompositionLocalProvider(LocalContentColor provides scheme.onSurface) {
                Surface(color = scheme.surfaceContainerLowest, modifier = Modifier.fillMaxSize()) {
                    ScanContent(onFound, onTypeInstead, onClose, accepts, hint, insteadLabel, refusedBody)
                }
            }
        }
    }
}

private enum class Access { ASKING, GRANTED, DENIED }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ScanContent(
    onFound: (String) -> Unit,
    onTypeInstead: () -> Unit,
    onClose: () -> Unit,
    accepts: (String) -> Boolean,
    @StringRes hint: Int,
    @StringRes insteadLabel: Int,
    @StringRes refusedBody: Int,
) {
    val context = LocalContext.current
    fun granted() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    var access by remember { mutableStateOf(if (granted()) Access.GRANTED else Access.ASKING) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        access = if (ok) Access.GRANTED else Access.DENIED
    }
    LaunchedEffect(Unit) { if (access == Access.ASKING) ask.launch(Manifest.permission.CAMERA) }
    // Back from Koda's settings page with the camera allowed.
    LifecycleResumeEffect(Unit) {
        if (access == Access.DENIED && granted()) access = Access.GRANTED
        onPauseOrDispose {}
    }

    val haptics = rememberKodaHaptics()
    var caught by remember { mutableStateOf<Rect?>(null) }
    val found by rememberUpdatedState(onFound)
    var link by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(link) {
        val read = link ?: return@LaunchedEffect
        haptics.confirm()
        delay(700)
        found(read)
    }

    Box(Modifier.fillMaxSize()) {
        when (access) {
            Access.GRANTED -> {
                CameraFeed(
                    onCode = { text, bounds ->
                        if (link == null) {
                            caught = bounds
                            link = text
                        }
                    },
                    accepts = accepts,
                    modifier = Modifier.fillMaxSize(),
                )
                ScanFrame(caught = caught, modifier = Modifier.fillMaxSize())
            }
            Access.DENIED -> CameraRefused(onTypeInstead, insteadLabel, refusedBody, Modifier.align(Alignment.Center))
            Access.ASKING -> {}
        }

        Row(
            Modifier.systemBarsPadding().padding(16.dp).align(Alignment.TopStart),
        ) {
            FilledTonalIconButton(onClick = onClose) { Icon(Icons.Rounded.Close, stringResource(R.string.cloud_close)) }
        }

        if (access == Access.GRANTED) {
            Column(
                Modifier.align(Alignment.BottomCenter).systemBarsPadding().padding(bottom = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ScanHint(caught = link != null, hint = hint)
                AnimatedVisibility(link == null, enter = fadeIn(), exit = fadeOut()) {
                    FilledTonalButton(onClick = onTypeInstead, shape = CircleShape) {
                        Icon(Icons.Rounded.Keyboard, null, Modifier.size(18.dp))
                        Text(stringResource(insteadLabel), Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
    }
}

/** What to do, in a pill at the foot: point at the code, then that it was caught. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ScanHint(caught: Boolean, @StringRes hint: Int) {
    Surface(
        color = if (caught) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (caught) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurface,
        shape = CircleShape,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        val motion = MaterialTheme.motionScheme
        val appear = motion.defaultEffectsSpec<Float>()
        val grow = motion.fastSpatialSpec<Float>()
        val leave = motion.fastEffectsSpec<Float>()
        AnimatedContent(
            targetState = caught,
            transitionSpec = { (fadeIn(appear) + scaleIn(grow, initialScale = 0.8f)) togetherWith fadeOut(leave) },
            label = "scanHint",
        ) { done ->
            Row(
                Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(if (done) Icons.Rounded.Check else Icons.Rounded.QrCodeScanner, null, Modifier.size(20.dp))
                Text(
                    stringResource(if (done) R.string.cloud_scan_caught else hint),
                    style = MaterialTheme.typography.titleSmall,
                )
            }
        }
    }
}

/** The camera was refused: what that costs, and the two ways on. */
@Composable
private fun CameraRefused(
    onTypeInstead: () -> Unit,
    @StringRes insteadLabel: Int,
    @StringRes refusedBody: Int,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Column(
        modifier.padding(32.dp).widthIn(max = 420.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(72.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.CameraAlt, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        }
        Text(
            stringResource(R.string.cloud_camera_refused_title),
            style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
        )
        Text(
            stringResource(refusedBody),
            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
            onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            },
            modifier = Modifier.height(56.dp),
            shape = RoundedCornerShape(22.dp),
        ) { Text(stringResource(R.string.cloud_camera_settings)) }
        FilledTonalButton(onClick = onTypeInstead, modifier = Modifier.height(56.dp), shape = RoundedCornerShape(22.dp)) {
            Text(stringResource(insteadLabel))
        }
    }
}

/**
 * The back camera's picture, read for a pairing QR code frame by frame. [onCode]
 * gets the link and where the code sits, in this view's own pixels, once.
 */
@Composable
private fun CameraFeed(onCode: (String, Rect) -> Unit, accepts: (String) -> Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val latest by rememberUpdatedState(onCode)
    val executor = remember { Executors.newSingleThreadExecutor() }
    val controller = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(LifecycleCameraController.IMAGE_ANALYSIS)
            imageAnalysisBackpressureStrategy = ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
            setImageAnalysisAnalyzer(executor, PairingCodeAnalyzer(accepts) { text, bounds ->
                ContextCompat.getMainExecutor(context).execute { latest(text, bounds) }
            })
        }
    }
    DisposableEffect(owner) {
        controller.bindToLifecycle(owner)
        onDispose {
            controller.unbind()
            controller.clearImageAnalysisAnalyzer()
            executor.shutdown()
        }
    }
    AndroidView(
        factory = { PreviewView(it).apply { this.controller = controller } },
        modifier = modifier,
    )
}

/**
 * Reads each frame's brightness for a QR code with zxing, which needs no Play
 * services. The camera hands frames over unrotated, and so they are read: a QR
 * code reads at any angle, and CameraX gives the matrix from those frames to the
 * view (`COORDINATE_SYSTEM_VIEW_REFERENCED`), so the code's place on screen
 * comes out exact whatever the phone's rotation and the preview's crop.
 */
private class PairingCodeAnalyzer(
    private val accepts: (String) -> Boolean,
    private val found: (String, Rect) -> Unit,
) : ImageAnalysis.Analyzer {
    private val reader = QRCodeReader()
    private val hints = mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE))
    @Volatile private var toView: Matrix? = null
    @Volatile private var done = false
    private var buffer = ByteArray(0)

    override fun getTargetCoordinateSystem(): Int = ImageAnalysis.COORDINATE_SYSTEM_VIEW_REFERENCED

    override fun updateTransform(matrix: Matrix?) {
        toView = matrix
    }

    override fun analyze(image: ImageProxy) {
        image.use {
            if (done) return
            val plane = it.planes[0]
            val stride = plane.rowStride
            val width = it.width
            val height = it.height
            val bytes = plane.buffer.apply { rewind() }
            val needed = stride * height
            if (buffer.size != needed) buffer = ByteArray(needed)
            bytes.get(buffer, 0, min(bytes.remaining(), needed))
            val source = PlanarYUVLuminanceSource(buffer, stride, height, 0, 0, width, height, false)
            val result = try {
                reader.decode(BinaryBitmap(HybridBinarizer(source)), hints)
            } catch (_: ReaderException) {
                return
            } finally {
                reader.reset()
            }
            val text = result.text ?: return
            if (!accepts(text)) return
            done = true
            found(text, bounds(result.resultPoints.map { p -> floatArrayOf(p.x, p.y) }))
        }
    }

    /**
     * The code's outline from its finders' centres (bottom-left, top-left,
     * top-right): the fourth corner completes the square, and the edge is about
     * an eighth further out than the centres, where each finder's outer ring is.
     */
    private fun bounds(points: List<FloatArray>): Rect {
        if (points.size < 3) return Rect.Zero
        val (a, b, c) = points
        val corners = listOf(a, b, c, floatArrayOf(a[0] + c[0] - b[0], a[1] + c[1] - b[1]))
        val cx = corners.sumOf { it[0].toDouble() }.toFloat() / 4f
        val cy = corners.sumOf { it[1].toDouble() }.toFloat() / 4f
        val flat = FloatArray(8)
        corners.forEachIndexed { i, p ->
            flat[i * 2] = cx + (p[0] - cx) * 1.24f
            flat[i * 2 + 1] = cy + (p[1] - cy) * 1.24f
        }
        toView?.mapPoints(flat)
        var left = Float.MAX_VALUE; var top = Float.MAX_VALUE; var right = -Float.MAX_VALUE; var bottom = -Float.MAX_VALUE
        for (i in 0 until 4) {
            left = min(left, flat[i * 2]); right = max(right, flat[i * 2])
            top = min(top, flat[i * 2 + 1]); bottom = max(bottom, flat[i * 2 + 1])
        }
        return Rect(left, top, right, bottom)
    }
}

/**
 * Four rounded corners where the code should be, breathing and drifting while
 * they look; on a catch they spring onto the code (the theme's expressive
 * spatial spring), turn the accent, and the code behind fills with it while a
 * loading indicator shows the pairing is on its way. The camera outside the
 * frame is dimmed, so the eye goes to it.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ScanFrame(caught: Rect?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val still = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val colors = MaterialTheme.colorScheme
    var size by remember { mutableStateOf(Size.Zero) }
    val frame = remember { Animatable(Rect.Zero, Rect.VectorConverter) }
    val fill = remember { Animatable(0f) }
    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<Rect>()
    val effects = MaterialTheme.motionScheme.slowEffectsSpec<Float>()

    fun hunting(size: Size, t: Float): Rect {
        val breathe = if (still) 1f else 1f + 0.035f * sin(t * 2.2f)
        val side = min(size.width, size.height) * 0.64f * breathe
        val dx = if (still) 0f else 7f * sin(t * 0.9f)
        val dy = if (still) 0f else 6f * sin(t * 1.3f + 1f)
        val left = (size.width - side) / 2f + dx
        val top = size.height * 0.44f - side / 2f + dy
        return Rect(left, top, left + side, top + side)
    }

    // Hunting: follow the breathing square every frame until a code is caught.
    LaunchedEffect(size, caught == null) {
        if (size == Size.Zero || caught != null) return@LaunchedEffect
        if (still) {
            frame.snapTo(hunting(size, 0f))
            return@LaunchedEffect
        }
        var start = 0L
        while (true) {
            val now = withFrameNanos { it }
            if (start == 0L) start = now
            frame.snapTo(hunting(size, (now - start) / 1e9f))
        }
    }
    LaunchedEffect(caught) {
        val code = caught ?: return@LaunchedEffect
        val pad = 14f * context.resources.displayMetrics.density
        val target = Rect(code.left - pad, code.top - pad, code.right + pad, code.bottom + pad)
        if (still) {
            frame.snapTo(target)
            fill.snapTo(1f)
        } else {
            coroutineScope {
                launch { frame.animateTo(target, spatial) }
                launch { fill.animateTo(1f, effects) }
            }
        }
    }

    Box(modifier.onSizeChanged { size = Size(it.width.toFloat(), it.height.toFloat()) }) {
        Canvas(Modifier.fillMaxSize()) {
            val r = frame.value
            if (r.width <= 0f) return@Canvas
            val corner = 28.dp.toPx()
            // The camera dimmed outside the frame.
            val outside = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(Rect(Offset.Zero, this@Canvas.size))
                addRoundRect(RoundRect(r, CornerRadius(corner)))
            }
            drawPath(outside, colors.scrim, alpha = 0.42f)
            if (fill.value > 0f) {
                drawRoundRect(colors.tertiary, r.topLeft, r.size, CornerRadius(corner), alpha = 0.22f * fill.value)
            }
            val stroke = 5.dp.toPx()
            val reach = min(r.width, r.height) * 0.22f
            val bend = min(corner, reach * 0.8f)
            val path = Path()
            val corners = listOf(
                Triple(r.topLeft, 1f, 1f), Triple(r.topRight, -1f, 1f),
                Triple(r.bottomRight, -1f, -1f), Triple(r.bottomLeft, 1f, -1f),
            )
            for ((p, sx, sy) in corners) {
                // Along one edge, round the corner, along the other.
                path.moveTo(p.x, p.y + sy * reach)
                path.lineTo(p.x, p.y + sy * bend)
                path.quadraticTo(p.x, p.y, p.x + sx * bend, p.y)
                path.lineTo(p.x + sx * reach, p.y)
            }
            val ink = androidx.compose.ui.graphics.lerp(colors.onSurface, colors.tertiary, fill.value)
            drawPath(path, colors.scrim, alpha = 0.35f, style = Stroke(stroke + 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(path, ink, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        // The pairing starting, at the heart of the code that was read.
        caught?.let { code ->
            val half = 26.dp
            val density = context.resources.displayMetrics.density
            AnimatedVisibility(
                visible = fill.value > 0.5f,
                enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) + scaleIn(MaterialTheme.motionScheme.fastSpatialSpec()),
                modifier = Modifier.offset {
                    IntOffset((code.center.x - half.value * density).roundToInt(), (code.center.y - half.value * density).roundToInt())
                },
            ) {
                ContainedLoadingIndicator(Modifier.size(half * 2))
            }
        }
    }
}
