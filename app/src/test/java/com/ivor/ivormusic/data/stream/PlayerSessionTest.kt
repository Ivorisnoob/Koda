package com.ivor.ivormusic.data.stream

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Answers
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

/** [PlayerSession] over the real request classes, with YouTube answered by an interceptor. */
class PlayerSessionTest {
    private var minted = 0
    private var refuses: (token: String) -> Boolean = { false }

    private val http = OkHttpClient.Builder().addInterceptor { chain ->
        val request = chain.request()
        val body = when {
            request.url.encodedPath.endsWith("/visitor_id") ->
                """{"responseContext":{"visitorData":"token-${++minted}"}}"""
            refuses(request.header("X-Goog-Visitor-Id").orEmpty()) ->
                """{"playabilityStatus":{"status":"LOGIN_REQUIRED","reason":"not a bot"}}"""
            else -> """{"playabilityStatus":{"status":"OK"},"streamingData":{"adaptiveFormats":[]}}"""
        }
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
            .body(body.toResponseBody()).build()
    }.build()

    private val context: Context = mock(Context::class.java).also { context ->
        val editor = mock(SharedPreferences.Editor::class.java, Answers.RETURNS_SELF)
        val prefs = mock(SharedPreferences::class.java)
        `when`(prefs.edit()).thenReturn(editor)
        `when`(context.applicationContext).thenReturn(context)
        `when`(context.getSharedPreferences(any(), anyInt())).thenReturn(prefs)
    }

    private val session = PlayerSession(
        VisitorIdentity(context, http, http, "1", "test") { "US" },
        PlayerApi(http, "key"),
        StreamProbe(http, "test"),
    )

    @Before fun fresh() = reset()

    @After fun leaveNothingBehind() = reset()

    private fun reset() {
        VisitorIdentity.forget(context)
        VisitorIdentity.resetReplacementBudget()
        BotCheckVerdict.reset()
    }

    /** A song tapped during the hold must not go out on the token just refused and stop there. */
    @Test fun aRequestDuringTheHoldGetsANewToken() = runBlocking {
        refuses = { it == "token-1" }
        BotCheckVerdict.note("earlier")

        val outcome = session.visionOs("song")

        assertNotNull(outcome.answer)
        assertEquals("token-2", outcome.visitorData)
    }

    @Test fun tappingOnThroughABlockStopsMintingAtTheBudget() = runBlocking {
        refuses = { true }

        val outcomes = List(10) { session.visionOs("song-$it") }

        assertEquals("the first token and four replacements", 5, minted)
        assertTrue(outcomes.all { it.botChecked })
    }
}
