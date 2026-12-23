package com.ivor.ivormusic.service

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.ivor.ivormusic.data.ThemePreferences
import com.ivor.ivormusic.data.equalizer.EqConfig
import com.ivor.ivormusic.data.equalizer.EqMath
import com.ivor.ivormusic.data.equalizer.EqSound
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AudioOutputKind { SPEAKER, WIRED, USB, BLUETOOTH, OTHER }

/** Where the sound is coming out. [name] is the device's own, blank when it has none worth showing. */
data class AudioOutput(val kind: AudioOutputKind, val name: String = "") {
    /** What a per-output sound is stored under; frozen. */
    val key: String get() = if (name.isBlank()) kind.name.lowercase() else "${kind.name.lowercase()}:$name"
}

/**
 * The equalizer's one switchboard: what is stored, which output is playing,
 * and the [EqProgram]s the audio threads run.
 *
 * Transport in the sense `VisualizerBus` is, not a repository: the only thing
 * kept is one key of the settings file, read back through its change listener,
 * so a restored backup applies at once. It is an object because the music
 * service, the video player and two screens must all hear the same change in
 * the same instant, and a drag is heard before it is stored ([preview]).
 *
 * Main thread only, apart from [music] and [video], which any thread may read.
 */
object EqualizerControl {
    private const val KEY = "equalizer"

    private var prefs: SharedPreferences? = null
    private lateinit var audio: AudioManager
    private val main = Handler(Looper.getMainLooper())

    private val _config = MutableStateFlow(EqConfig())
    val config: StateFlow<EqConfig> = _config.asStateFlow()

    private val _output = MutableStateFlow(AudioOutput(AudioOutputKind.SPEAKER))
    val output: StateFlow<AudioOutput> = _output.asStateFlow()

    /** The sound on the current output, including a change still under the finger. */
    private val _sound = MutableStateFlow(EqSound())
    val sound: StateFlow<EqSound> = _sound.asStateFlow()

    private val _comparing = MutableStateFlow(false)
    /** The original is playing for as long as this is true. */
    val comparing: StateFlow<Boolean> = _comparing.asStateFlow()

    @Volatile var music: EqProgram = EqProgram.OFF
        private set
    @Volatile var video: EqProgram = EqProgram.OFF
        private set

    // Held here because SharedPreferences keeps only a weak reference.
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
        // A null key is the whole file cleared, which a restore does.
        if (key == KEY || key == null) {
            val stored = EqConfig.decode(p.getString(KEY, null))
            if (stored != _config.value) {
                _config.value = stored
                refresh()
            }
        }
    }

    private val devices = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) = deviceChanged()
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = deviceChanged()
    }

    /** Safe to call from everywhere that needs it; only the first does anything. */
    fun start(context: Context) {
        if (prefs != null) return
        val app = context.applicationContext
        audio = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val store = app.getSharedPreferences(ThemePreferences.PREFS_NAME, Context.MODE_PRIVATE)
        prefs = store
        store.registerOnSharedPreferenceChangeListener(listener)
        _config.value = EqConfig.decode(store.getString(KEY, null))
        _output.value = currentOutput()
        audio.registerAudioDeviceCallback(devices, main)
        refresh()
    }

    /** Hear [sound] now without storing it: a drag in progress. */
    fun preview(sound: EqSound) {
        _sound.value = sound
        publish()
    }

    /** Hear it and keep it, for this output or for all of them. */
    fun set(sound: EqSound) = setConfig(_config.value.withSound(_output.value.key, sound))

    fun setConfig(config: EqConfig) {
        _config.value = config
        prefs?.edit()?.putString(KEY, config.encode())?.apply()
        refresh()
    }

    /** While true the original plays at the equalized level, so the ear compares tone and not loudness. */
    fun compare(original: Boolean) {
        if (_comparing.value == original) return
        _comparing.value = original
        publish()
    }

    private fun refresh() {
        _sound.value = _config.value.soundFor(_output.value.key)
        publish()
    }

    private fun publish() {
        val program = programFor(_sound.value, _comparing.value)
        music = program
        video = if (_config.value.videos) program else EqProgram.OFF
    }

    private fun deviceChanged() {
        updateOutput()
        // The route can follow the device by a moment.
        main.removeCallbacks(updateOutputLater)
        main.postDelayed(updateOutputLater, 700)
    }

    private val updateOutputLater = Runnable { updateOutput() }

    private fun updateOutput() {
        val now = currentOutput()
        if (now == _output.value) return
        _output.value = now
        refresh()
    }

    private fun currentOutput(): AudioOutput {
        val routed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                audio.getAudioDevicesForAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
                )
            }.getOrDefault(emptyList())
        } else emptyList()
        val candidates = routed.ifEmpty {
            runCatching { audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList() }.getOrDefault(emptyList())
        }
        // Before Android 13 the list is everything connected, and media goes to
        // the most personal of them.
        return candidates.map(::describe).minByOrNull {
            when (it.kind) {
                AudioOutputKind.BLUETOOTH -> 0
                AudioOutputKind.USB -> 1
                AudioOutputKind.WIRED -> 2
                AudioOutputKind.SPEAKER -> 3
                AudioOutputKind.OTHER -> 4
            }
        } ?: AudioOutput(AudioOutputKind.SPEAKER)
    }

    private fun describe(device: AudioDeviceInfo): AudioOutput {
        val kind = when (device.type) {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER, AudioDeviceInfo.TYPE_HEARING_AID -> AudioOutputKind.BLUETOOTH
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_LINE_ANALOG -> AudioOutputKind.WIRED
            AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE -> AudioOutputKind.USB
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> AudioOutputKind.SPEAKER
            else -> AudioOutputKind.OTHER
        }
        // The phone's own outputs carry the phone's model, which names nothing.
        val name = device.productName?.toString()?.trim().orEmpty()
            .takeIf { it.isNotBlank() && it != Build.MODEL && (kind == AudioOutputKind.BLUETOOTH || kind == AudioOutputKind.USB) }
            .orEmpty()
        return AudioOutput(kind, name)
    }

    /**
     * The filters for [sound] and the level that goes with them.
     *
     * The automatic level gives back exactly what the curve adds at its highest
     * point, so a full-scale recording still fits. Switching the equalizer on
     * is therefore never louder than leaving it off.
     */
    internal fun programFor(sound: EqSound, comparing: Boolean = false): EqProgram {
        if (!sound.enabled) return EqProgram.OFF
        val gains = EqMath.solve(sound.bands)
        val correction = sound.headphone?.filters.orEmpty()
        val level = if (sound.autoLevel) {
            -EqMath.peakDb(EqMath.bandFilters(gains) + correction)
        } else {
            sound.level + (sound.headphone?.preamp ?: 0f)
        }
        return if (comparing) EqProgram(FloatArray(EqMath.BAND_COUNT), emptyList(), level)
        else EqProgram(gains, correction, level)
    }
}
