package com.ivor.ivormusic.ui.auth

import android.webkit.WebView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.webkit.ProxyController
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.proxy.KodaProxy
import com.ivor.ivormusic.data.proxy.ProxyBridge
import com.ivor.ivormusic.util.KLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.webkit.ProxyConfig as WebViewProxyConfig

private const val TAG = "SignInProxy"

private enum class GateState { WAITING, READY, UNSUPPORTED, FAILED, DIRECT }

/**
 * Shows [content], the sign-in WebView, only once the WebView's traffic goes
 * the way the rest of Koda's does.
 *
 * With no proxy on, [content] shows at once and nothing changes. With one on,
 * every WebView in the app is pointed at a [ProxyBridge] on loopback for as
 * long as this is on screen, and the override is taken off again when it
 * leaves. Where the phone's WebView cannot take a proxy, or the bridge cannot
 * start, the page is not opened: the person is told why, and may choose to
 * sign in without the proxy this one time.
 */
@Composable
internal fun SignInProxyGate(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val proxied = remember { KodaProxy.isActive }
    var state by remember {
        mutableStateOf(
            when {
                !proxied -> GateState.DIRECT
                !WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE) -> GateState.UNSUPPORTED
                else -> GateState.WAITING
            }
        )
    }

    if (proxied && state != GateState.UNSUPPORTED) {
        DisposableEffect(Unit) {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
            val executor = ContextCompat.getMainExecutor(context)
            // Set from the IO thread as soon as the bridge listens, so a
            // dialog closed while it is still starting closes it too.
            val live = java.util.concurrent.atomic.AtomicReference<ProxyBridge?>(null)
            val disposed = java.util.concurrent.atomic.AtomicBoolean(false)
            var overridden = false
            scope.launch {
                val started = withContext(Dispatchers.IO) {
                    try {
                        val b = ProxyBridge(
                            routing = { KodaProxy.currentRouting() },
                            credentials = KodaProxy::credentialsFor,
                        ).start()
                        live.set(b)
                        if (disposed.get()) {
                            live.getAndSet(null)?.let { runCatching { it.close() } }
                            null
                        } else {
                            b
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        KLog.w(TAG, "Sign-in bridge did not start", e)
                        null
                    }
                }
                if (started == null) {
                    if (state == GateState.WAITING) state = GateState.FAILED
                    return@launch
                }
                try {
                    // No bypass rules: the WebView keeps its own implicit
                    // ones for localhost, and every other host goes through
                    // the bridge, which applies Koda's own bypass list.
                    val override = WebViewProxyConfig.Builder()
                        .addProxyRule("127.0.0.1:${started.port}")
                        .build()
                    ProxyController.getInstance().setProxyOverride(override, executor) {
                        if (state == GateState.WAITING) state = GateState.READY
                    }
                    overridden = true
                } catch (e: Exception) {
                    KLog.w(TAG, "WebView refused the proxy override", e)
                    if (state == GateState.WAITING) state = GateState.FAILED
                }
            }
            onDispose {
                scope.cancel()
                if (overridden) {
                    runCatching { ProxyController.getInstance().clearProxyOverride(executor) {} }
                }
                disposed.set(true)
                live.getAndSet(null)?.let { b -> Thread { runCatching { b.close() } }.start() }
            }
        }
    }

    when (state) {
        GateState.DIRECT, GateState.READY -> content()
        GateState.WAITING -> Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            CircularProgressIndicator()
        }
        GateState.UNSUPPORTED, GateState.FAILED -> Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = stringResource(
                    if (state == GateState.UNSUPPORTED) R.string.proxy_sign_in_unsupported
                    else R.string.proxy_sign_in_failed
                ),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            OutlinedButton(onClick = { state = GateState.DIRECT }) {
                Text(stringResource(R.string.proxy_sign_in_direct))
            }
        }
    }
}

/**
 * Takes WebRTC out of every page this WebView opens while a proxy is on, so a
 * page cannot learn the phone's own address through a peer connection that
 * goes around the proxy. Sign-in pages have no use for it.
 */
// Public in current androidx.webkit, and marked restricted in some older
// releases of the same method; the feature check below is what guards it.
@android.annotation.SuppressLint("RestrictedApi")
internal fun WebView.withoutWebRtcWhenProxied() {
    if (!KodaProxy.isActive) return
    if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return
    runCatching {
        WebViewCompat.addDocumentStartJavaScript(this, NO_WEBRTC, setOf("*"))
    }.onFailure { KLog.w(TAG, "Could not remove WebRTC from the sign-in page", it) }
}

private const val NO_WEBRTC = """
(function () {
  var names = ['RTCPeerConnection', 'webkitRTCPeerConnection', 'RTCDataChannel',
               'RTCSessionDescription', 'RTCIceCandidate'];
  for (var i = 0; i < names.length; i++) {
    try { delete window[names[i]]; } catch (e) {}
    try { Object.defineProperty(window, names[i], { value: undefined, configurable: false }); } catch (e) {}
  }
  try {
    if (navigator.mediaDevices) {
      Object.defineProperty(navigator.mediaDevices, 'getUserMedia', { value: undefined });
    }
  } catch (e) {}
})();
"""
