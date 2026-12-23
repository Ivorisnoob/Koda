package com.ivor.ivormusic.data.youtube

import com.ivor.ivormusic.data.CaptionTrack
import com.ivor.ivormusic.data.SessionManager
import com.ivor.ivormusic.data.VttCue
import com.ivor.ivormusic.data.WebVttParser
import com.ivor.ivormusic.data.YouTubeRateLimit
import com.ivor.ivormusic.data.oneAtATime
import com.ivor.ivormusic.util.KLog
import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import java.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

/**
 * YouTube's machine translation of captions, by the two ways it answers.
 *
 * Both run on YouTube's servers. The player's own Auto-translate menu asks the
 * caption URL again with `tlang=<language>` and gets the finished track back.
 * Since 2025 YouTube answers that with HTTP 429 unless the caller is signed in,
 * and often even then, so signed out it is not worth a request. The other way
 * is the service behind "Translate to..." under a comment, which takes any text
 * from anyone: the original track is fetched as usual and its sentences are
 * sent through it.
 *
 * Shapes read from youtubei.js 18.3 (`interact.translate`) and the refusals
 * from yt-dlp #13831 and OpenTubeX #3570, December 2026. Not yet probed live
 * by Koda.
 */
internal class CaptionTranslator(
    private val http: YouTubeHttp,
    private val webApi: WebApi,
    private val sessionManager: SessionManager,
) {
    /**
     * [track] as YouTube itself translates it, or null when it won't: signed
     * out, refused, or refused lately. A refusal is about this one feature, so
     * it never arms the app-wide rate limit hold.
     */
    suspend fun translatedTrack(track: CaptionTrack, language: String): List<VttCue>? =
        withContext(Dispatchers.IO) {
            val session = sessionManager.captureSession() ?: return@withContext null
            if (System.currentTimeMillis() < refusedUntil) return@withContext null
            try {
                val request = Request.Builder()
                    .url(track.srtUrl + "&tlang=" + URLEncoder.encode(language, "UTF-8"))
                    .addHeader("User-Agent", BROWSER_USER_AGENT)
                    .authenticate(session, "https://www.youtube.com")
                    .build()
                // Rate limiting can also be a redirect to a page on google.com,
                // and OkHttp would take the account's cookies along.
                val client = http.okHttpClient.newBuilder().followRedirects(false).build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        KLog.w(YOUTUBE_TAG, "Caption translation to $language refused: HTTP ${response.code}")
                        if (response.code == 429 || response.isRedirect) refusedUntil = System.currentTimeMillis() + REFUSAL_HOLD_MS
                        return@withContext null
                    }
                    response.body?.string()?.let(WebVttParser::parse)?.oneAtATime()?.takeIf { it.isNotEmpty() }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                KLog.w(YOUTUBE_TAG, "Caption translation to $language failed: ${e.message}")
                null
            }
        }

    /**
     * The original cues to translate from. SubRip rather than WebVTT: the
     * WebVTT of auto-generated captions repeats every line as it scrolls, and
     * SubRip holds each one once.
     */
    suspend fun originalCues(track: CaptionTrack): List<VttCue> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(track.srtUrl)
                .addHeader("User-Agent", BROWSER_USER_AGENT)
                .build()
            http.okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    KLog.w(YOUTUBE_TAG, "Captions to translate failed: HTTP ${response.code}")
                    return@withContext emptyList()
                }
                response.body?.string()?.let(WebVttParser::parse).orEmpty()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.w(YOUTUBE_TAG, "Captions to translate failed: ${e.message}")
            emptyList()
        }
    }

    /**
     * [text] translated into [language], line for line where it can be, or null.
     *
     * Always signed out: it is a comment action, and nothing about watching
     * with translated captions should be done in the account's name.
     */
    suspend fun translate(text: String, language: String): String? = withContext(Dispatchers.IO) {
        request(text, language) ?: withoutSymbols(text)
            // The service refuses emoji and some symbols with HTTP 400. A 429
            // is about how often it was asked, so asking again makes it worse.
            .takeIf { it != text && it.isNotBlank() && !YouTubeRateLimit.isHeld() }
            ?.let { request(it, language) }
    }

    private fun request(text: String, language: String): String? {
        val body = JSONObject()
            .put("context", webApi.webContext())
            .put("actions", JSONArray().put(commentTranslationAction(text, language)))
        val raw = webApi.postWatchApi("comment/perform_comment_action", body, session = null) ?: return null
        return parseTranslatedText(raw).also {
            if (it == null) KLog.w(YOUTUBE_TAG, "Caption translation to $language came back without text")
        }
    }

    private companion object {
        /** How long a refused caption translation is left alone. */
        const val REFUSAL_HOLD_MS = 30 * 60 * 1000L

        // Process-wide for the reason the caption cache is: another repository
        // instance would only be told the same.
        @Volatile
        private var refusedUntil = 0L
    }
}

/** The translated text in a `perform_comment_action` answer, or null. */
internal fun parseTranslatedText(raw: String): String? = try {
    firstObjectByKey(null, JSONObject(raw), "translatedContent")
        ?.optString("content")
        ?.takeIf { it.isNotBlank() }
} catch (e: org.json.JSONException) {
    null
}

/**
 * The `action` that asks for a comment to be translated, as YouTube's own web
 * client encodes it: type 22, blank ids (there is no comment), and the text and
 * language in field 31.
 */
internal fun commentTranslationAction(text: String, language: String): String {
    val translation = ProtoMessage()
        .message(3, ProtoMessage().message(1, ProtoMessage().string(1, text)))
        .string(2, " ")
        .string(4, language)
    val action = ProtoMessage()
        .number(1, 22)
        .string(3, " ")
        .string(5, " ")
        .number(2, 2)
        .string(23, " ")
        .message(31, translation)
    return URLEncoder.encode(Base64.getEncoder().encodeToString(action.bytes()), "UTF-8")
}

/** Letters, marks, digits, punctuation and spaces; line breaks are kept. */
internal fun withoutSymbols(text: String): String = NOT_TEXT.replace(text, "")

private val NOT_TEXT = Regex("[^\\p{L}\\p{M}\\p{N}\\p{P}\\p{Z}\\n]")

/** Just enough protocol buffers to write one message. */
private class ProtoMessage {
    private val out = ByteArrayOutputStream()

    fun number(field: Int, value: Int) = apply {
        varint(field shl 3)
        varint(value)
    }

    fun string(field: Int, value: String) = bytes(field, value.toByteArray(Charsets.UTF_8))

    fun message(field: Int, value: ProtoMessage) = bytes(field, value.bytes())

    fun bytes(): ByteArray = out.toByteArray()

    private fun bytes(field: Int, value: ByteArray) = apply {
        varint(field shl 3 or 2)
        varint(value.size)
        out.write(value, 0, value.size)
    }

    private fun varint(value: Int) {
        var left = value
        while (left > 0x7f) {
            out.write(left and 0x7f or 0x80)
            left = left ushr 7
        }
        out.write(left)
    }
}
