package com.ivor.ivormusic.cloud

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * The server's HTTP API: protobuf bodies the client made, sent as they are
 * (koda-cloud `docs/protocol.md`). No cookies and no cache: every request
 * carries its own session token.
 */
internal class CloudHttp(val origin: String) {

    /** A request the server refused, or one that never got an answer (`status` 0). */
    class Failure(val status: Int, val code: String, detail: String) : Exception(detail) {
        val friendly: String
            get() = when (code) {
                "" -> message.orEmpty()
                "session_expired" -> "This device's Koda Cloud session ended. It signs in again by itself."
                "device_removed" -> "This device was removed from your Koda Cloud account."
                "not_found" -> "That code isn't valid any more. Start again with a new one."
                "registration_closed" -> "This server isn't taking new accounts."
                "rate_limited" -> "Too many tries. Wait a minute and try again."
                "limit_reached" -> "This account has reached its limit on this server."
                "maintenance" -> "The server is down for maintenance. Try again later."
                else -> "The server refused the request ($code)."
            }
    }

    suspend fun send(method: String, path: String, body: ByteArray? = null, token: String? = null): ByteArray =
        withContext(Dispatchers.IO) {
            val builder = Request.Builder()
                .url(origin.trimEnd('/') + path)
                .header("Accept", PROTOBUF)
            if (token != null) builder.header("Authorization", "Bearer $token")
            val payload = body?.toRequestBody(PROTOBUF.toMediaType())
            when (method) {
                "GET" -> builder.get()
                "DELETE" -> if (payload != null) builder.delete(payload) else builder.delete()
                else -> builder.method(method, payload ?: ByteArray(0).toRequestBody(PROTOBUF.toMediaType()))
            }
            val response = try {
                client.newCall(builder.build()).execute()
            } catch (e: IOException) {
                throw Failure(0, "", "Couldn't reach the Koda Cloud server. Check your connection and the server address.")
            }
            response.use { r ->
                val bytes = r.body?.bytes() ?: ByteArray(0)
                if (!r.isSuccessful) {
                    val code = try { JSONObject(String(bytes)).optString("code") } catch (e: Exception) { "" }
                    throw Failure(r.code, code.ifEmpty { "http_${r.code}" }, "The server answered ${r.code}.")
                }
                bytes
            }
        }

    companion object {
        private const val PROTOBUF = "application/x-protobuf"

        // Long enough for the pairing mailbox's 20 s wait.
        private val client: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(40, TimeUnit.SECONDS)
                .writeTimeout(40, TimeUnit.SECONDS)
                .build()
        }
    }
}
