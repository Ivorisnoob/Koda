# Network protocol and playback verification

Open Settings → Advanced → Network Protocol. Automatic keeps system DNS order. The two forced modes filter system answers and check TCP destinations. A change evicts idle connections. An existing transfer may continue until the next request. An incompatible reused connection can fail before transmission. Try Automatic when the selected family is unavailable. The diagnostics switch shows the last 16 events in process memory. Turn it off to clear them.

YouTubeHttp owns the API, PlayerApi, stream probe and NewPipe clients. The ordinary request timeout is 30 seconds for connect and read, while resolution uses 4 seconds to connect, 5 to read and 8 overall. Media3 now uses its matching OkHttp extension beneath the existing music, video and short-form caches. Keep the bounded googlevideo ranges, per-client User-Agent and separate lossless cache. Stream expiry is handled in MusicStreamResolver. PlaybackRecovery can refresh the current occurrence and handles provider refusals separately. A 401, 403, 429 or bot check needs provider/session investigation. A VPN can change DNS, routing and public egress together. A successful VPN test alone does not establish an IPv6 fault.

## Proxy and IP-family precedence

Routing comes first. The IP setting never adds a direct route. The same policy covers app-managed OkHttp calls, including Media3 ranges, downloads, Coil, session artwork, Last.fm and ListenBrainz.

| Route | DNS and address family |
| --- | --- |
| Koda proxy off | Honor the system selector. For direct connections, filter the origin addresses and check the TCP peer. |
| Local destination or user bypass with Koda proxy on | Connect directly and apply the same family checks. Local exclusions use the host text without a DNS probe. |
| HTTP proxy | Resolve and filter the proxy endpoint. The proxy resolves the origin and chooses its family. An IPv4-only proxy may fail in IPv6-only mode. |
| SOCKS5 | Pass the unresolved destination to the platform SOCKS socket. The platform selects the proxy connection and the proxy selects the origin address. Neither family is guaranteed. |

Block is the default. A failed proxy or missing family does not authorize a direct retry. Selecting direct fallback explicitly allows local DNS and direct traffic. An enabled proxy with unreadable settings blocks requests until reconfigured. Proxy edits retire connections and invalidate resolved video URLs. HTTP Basic and SOCKS password authentication do not encrypt the connection to the proxy. Use a trusted network or secure tunnel.

Lossless requests never follow redirects. The configured servers are trusted origins and can use the selected proxy. External lossless media requires a public HTTPS hostname on port 443 and an exclusively direct route. If a proxy is selected for that host, even with direct fallback, Koda refuses the request before local DNS. A remote resolver would prevent validation of the destination IP. Use final URLs served by your configured origin for proxied playback.

The WebView sign-in bridge, proxy tester, Android services, external apps and VPN tunnels have separate transports. The bridge and tester do not enforce the OkHttp family setting. DNS64 and NAT64 can make an IPv6 peer reach an IPv4 origin. Changing access networks does not forcibly tear down active playback.

## Proxy checks on a device

Repeat the device procedure with HTTP and SOCKS5 proxies, both with and without passwords. Check proxy logs and local DNS for a fresh public hostname. Only the proxy endpoint should need local resolution under Block. Stop the proxy and verify that uncached public requests fail. Check an excluded local host separately. Change routes during playback, then verify fresh artwork, scrobbling and a new download. Keep credentials and signed URLs out of reports.

## Device procedure

1. Check `adb shell getprop ro.product.model`, `adb shell getprop ro.build.version.sdk` and `adb shell getprop ro.product.cpu.abilist`. For an ARMv7 device, build with `./gradlew --max-workers=2 -Pandroid.injected.build.abi=armeabi-v7a :app:assembleDebug` and install with `adb install -r app/build/intermediates/apk/debug/app-armeabi-v7a-debug.apk`. The debug package is com.ivor.ivormusic.debug. Preserve existing app data if a signing conflict occurs.
2. Enable diagnostics and start with Automatic. Test fresh search, thumbnails, lyrics, an uncached song, video, seeking past 10 MiB, a download and a background track. Repeat on Wi-Fi and cellular. Compare DNS, TCP, peer family and HTTP categories with and without the VPN. Do not share raw logs or playback links.
3. Switch modes during playback. Open another uncached item and check the new peer. On single-family access, verify the opposite mode fails and Automatic restores connectivity. Restart to verify persistence. Switch Wi-Fi to cellular during a track. Repeat after leaving an item paused until its signed link expires.
4. Replay cached media offline, play a local file, and test lossless file and DASH sources including seeking and downloads. Disable diagnostics. Run `./gradlew :app:connectedDebugAndroidTest` on a test device for the Media3 Range and cache fixture.
