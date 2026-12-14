package com.ivor.ivormusic.service

import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.proxy.KodaProxy
import com.ivor.ivormusic.util.KLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The Quick Settings proxy tile: one tap turns Koda's proxy on or off, back to
 * the proxy picked in Settings, without opening the app.
 *
 * With no usable proxy saved the tile is unavailable and says so; picking
 * and editing proxies stays in Settings > Proxy.
 */
class ProxyTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watching: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        watching?.cancel()
        watching = scope.launch { KodaProxy.config.collectLatest { renderTile() } }
    }

    override fun onStopListening() {
        watching?.cancel()
        watching = null
        super.onStopListening()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onClick() {
        super.onClick()
        val selected = KodaProxy.config.value.selected
        if (selected == null || !selected.isValid) {
            renderTile()
            return
        }
        // Turning the proxy off from the lock screen would let anyone holding
        // the phone send Koda's traffic direct, so that needs an unlock.
        // Turning it on doesn't.
        if (KodaProxy.config.value.enabled && isLocked) unlockAndRun { toggle() } else toggle()
    }

    private fun toggle() {
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    KodaProxy.update(applicationContext) { it.copy(enabled = !it.enabled) }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                KLog.w(TAG, "Could not switch the proxy", e)
            }
            renderTile()
        }
    }

    private fun renderTile() {
        val tile = qsTile ?: return
        val config = KodaProxy.config.value
        val selected = config.selected?.takeIf { it.isValid }
        tile.icon = Icon.createWithResource(this, R.drawable.ic_proxy_tile)
        tile.label = getString(R.string.proxy_tile_label)
        tile.state = when {
            selected == null -> Tile.STATE_UNAVAILABLE
            config.enabled -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                selected == null -> getString(R.string.proxy_tile_none)
                config.enabled -> selected.displayName
                else -> getString(R.string.proxy_tile_off)
            }
        }
        tile.updateTile()
    }

    private companion object {
        const val TAG = "ProxyTile"
    }
}
