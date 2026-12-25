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
import com.ivor.ivormusic.data.proxy.buildThroughProxy

/**
 * The server's HTTP API: protobuf bodies the client made, sent as they are
 * (koda-cloud `docs/protocol.md`). No cookies and no cache: every request
 * carries its own session token.
 */
internal class CloudHttp(val origin: String) {

    /**
     * A request the server refused, or one that never got an answer (`status` 0).
     * With `limit_reached`, [limit] names the plan's limit (`devices`,
     * `sync_bytes`, or `chain_links` for the chain's length).
     */
    class Failure(val status: Int, val code: String, detail: String, val limit: String? = null) : Exception(detail) {
        val friendly: String
            get() = when (code) {
                "" -> message.orEmpty()
                "session_expired" -> "This device's Koda Cloud session ended. It signs in again by itself."
                "device_removed" -> "This device was removed from your Koda Cloud account."
                "not_found" -> "That code isn't valid any more. Start again with a new one."
                "registration_closed" -> "This server isn't taking new accounts."
                "rate_limited" -> "Too many tries. Wait a minute and try again."
                "limit_reached" -> when (limit) {
                    // Also a push from a device past the limit (read-only), so it fits both.
                    "devices" -> "Your Koda Cloud plan's device limit is reached. Remove a device you no longer use."
                    "sync_bytes" -> "Your Koda Cloud storage is full, so changes wait on this device until there's room."
                    else -> "This account has reached its limit on this server."
                }
                "maintenance" -> "The server is down for maintenance. Try again later."
                else -> "The server refused the request ($code)."
            }
    }

    suspend fun send(method: String, path: String, body: ByteArray? = null, token: String? = null): ByteArray {
        val (status, bytes) = exchange(method, path, body, token)
        if (status !in 200..299) {
            val error = try { JSONObject(String(bytes)) } catch (e: Exception) { null }
            val code = error?.optString("code").orEmpty()
            val limit = error?.optString("limit")?.takeIf { it.isNotEmpty() }
            throw Failure(status, code.ifEmpty { "http_$status" }, "The server answered $status.", limit)
        }
        return bytes
    }

    /**
     * One request answered as it came, refusals included: the friends loop
     * hands the client whatever status and body the server gave. Throws only
     * when nothing came back.
     */
    suspend fun exchange(method: String, path: String, body: ByteArray? = null, token: String? = null): Pair<Int, ByteArray> =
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
            try {
                client.newCall(builder.build()).execute().use { r -> r.code to (r.body?.bytes() ?: ByteArray(0)) }
            } catch (e: IOException) {
                throw Failure(0, "", "Couldn't reach the Koda Cloud server. Check your connection and the server address.")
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
                .buildThroughProxy()
        }
    }
}
