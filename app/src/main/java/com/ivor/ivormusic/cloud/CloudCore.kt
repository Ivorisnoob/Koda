package com.ivor.ivormusic.cloud

import android.util.Base64
import com.ivor.ivormusic.util.KLog
import org.json.JSONArray
import org.json.JSONObject

/**
 * The JNI face of koda-cloud's Rust client: `libkodacloud.so`, built by
 * `cloud/build-client.sh` and packed from `jniLibs/`. A build without it loads
 * nothing and Koda Cloud says it isn't in that build.
 */
internal object KodaCloudNative {
    val isLoaded: Boolean = try {
        System.loadLibrary("kodacloud")
        true
    } catch (e: UnsatisfiedLinkError) {
        KLog.w("KodaCloud", "The Koda Cloud client isn't in this build")
        false
    }

    @JvmStatic
    external fun call(request: ByteArray): ByteArray?
}

/**
 * Koda Cloud's protocol lives in the Rust client (keys, the device chain,
 * pairing, sealing and opening ops, every body of the server's API); this calls
 * it with JSON, as Koda for iPhone and Mac does (koda-cloud `client/README.md`).
 */
internal object CloudCore {
    val isAvailable: Boolean get() = KodaCloudNative.isLoaded

    /** The client's refusal: `kind` is `malformed`, `conflict`, `refused`, ... */
    class Failure(val kind: String, message: String) : Exception(message)

    /** One call: `params` in, the answer's `ok` object out, or the refusal thrown. */
    fun call(method: String, params: JSONObject = JSONObject()): JSONObject {
        if (!isAvailable) throw Failure("unavailable", "This build of Koda doesn't include Koda Cloud.")
        val request = JSONObject().put("method", method).put("params", params).toString().toByteArray()
        val reply = KodaCloudNative.call(request)
            ?: throw Failure("internal", "Koda Cloud stopped unexpectedly.")
        val answer = JSONObject(String(reply))
        answer.optJSONObject("ok")?.let { return it }
        val error = answer.optJSONObject("error")
        throw Failure(
            error?.optString("kind").orEmpty().ifEmpty { "internal" },
            error?.optString("message").orEmpty().ifEmpty { "Koda Cloud stopped unexpectedly." }
        )
    }

    fun call(method: String, vararg params: Pair<String, Any?>): JSONObject =
        call(method, JSONObject().apply { for ((k, v) in params) put(k, v ?: JSONObject.NULL) })

    /** The base64 bytes an answer holds under [key]; null when it has none. */
    fun bytes(answer: JSONObject, key: String): ByteArray? =
        if (answer.isNull(key)) null else answer.optString(key).takeIf { it.isNotEmpty() }?.let { unb64(it) }

    fun b64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)
    fun unb64(text: String): ByteArray = Base64.decode(text, Base64.DEFAULT)

    val nowMs: Long get() = System.currentTimeMillis()

    fun strings(array: JSONArray?): List<String> =
        if (array == null) emptyList() else List(array.length()) { array.optString(it) }
}
