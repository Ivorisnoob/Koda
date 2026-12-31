package com.ivor.ivormusic.cloud

import com.ivor.ivormusic.util.KLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * One pairing attempt (koda-cloud `spec/v1/pairing.md`), from either side: this
 * device adding a new one (it opens a mailbox and shows its code and QR code),
 * or this device joining an account by scanning that QR code or typing the
 * code. The steps
 * and every check are the Rust client's; this relays mailbox messages and asks
 * the person to compare the digits.
 */
internal class CloudPairing(val role: Role) {
    enum class Role { ADD_DEVICE, JOIN }

    sealed interface Phase {
        data object Starting : Phase
        /** Show this code here; the other device scans [link] as a QR code, or types [code]. */
        data class ShowingCode(val code: String, val link: String) : Phase
        /** Both screens show these digits; the person says whether they match. */
        data class Comparing(val digits: String) : Phase
        /** Confirmed here; waiting for the other device. */
        data class Waiting(val digits: String) : Phase
        data object Finishing : Phase
        data object Done : Phase
        data class Failed(val reason: String) : Phase
    }

    private val _phase = MutableStateFlow<Phase>(Phase.Starting)
    val phase: StateFlow<Phase> = _phase.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var pair: Long? = null
    private var mailbox = ""
    private var token = ""
    private var seen = 0L
    private var http: CloudHttp? = null
    private var newAccount: Long? = null
    private var loop: Job? = null

    val isFinished: Boolean get() = _phase.value is Phase.Done || _phase.value is Phase.Failed

    // MARK: Starting

    /** Adds a new device to this device's account. */
    fun startAddingDevice() {
        loop = scope.launch {
            try {
                KodaCloud.onService {
                    val account = KodaCloud.accountHandle
                    val origin = KodaCloud.origin
                    if (account == null || origin == null) {
                        throw CloudCore.Failure("malformed", "This device isn't in a Koda Cloud account.")
                    }
                    val http = CloudHttp(origin).also { http = it }
                    // The chain must be the newest this device can see before it states its head.
                    val session = KodaCloud.session(origin)
                    KodaCloud.fetchChain(account, origin, session)
                    val opened = CloudCore.call("mailbox.open_read", "body" to CloudCore.b64(http.send("POST", "/v1/pairing")))
                    mailbox = opened.optString("mailbox_url")
                    token = opened.optString("token")
                    val started = CloudCore.call(
                        "pair.existing", "account" to account,
                        "mailbox_id" to opened.optString("mailbox_id"), "now_ms" to CloudCore.nowMs,
                    )
                    pair = started.optLong("pair").takeIf { started.has("pair") }
                    val link = CloudCore.call("mailbox.link", "origin" to origin, "mailbox_id" to opened.optString("mailbox_id"))
                    _phase.value = Phase.ShowingCode(opened.optString("code").uppercase(), link.optString("link"))
                }
                readMessages()
            } catch (e: Exception) {
                fail(e)
            }
        }
    }

    /** Joins the account whose device shows [code], on [server]. */
    fun startJoining(code: String, server: String) {
        val cleaned = code.lowercase().filter { it.isLetterOrDigit() }
        join { JoinTarget(server, code = cleaned, scannedMailbox = null) }
    }

    /** Joins the account whose device showed the QR code [link]: it names the server and the mailbox. */
    fun startJoining(link: String) {
        join {
            val read = CloudCore.call("mailbox.read_link", "link" to link)
            JoinTarget(read.optString("origin"), code = null, scannedMailbox = read.optString("mailbox_id"))
        }
    }

    /** Where to join, by a typed code or a scanned mailbox. */
    private class JoinTarget(val server: String, val code: String?, val scannedMailbox: String?)

    /** [target] runs on the service, so a link that doesn't read fails the pairing on screen. */
    private fun join(target: () -> JoinTarget) {
        loop = scope.launch {
            try {
                KodaCloud.onService {
                    // The account joined belongs to the profile active now.
                    KodaCloud.settleOnActiveProfile()
                    KodaCloud.requireNoGoogle()
                    val to = target()
                    val origin = KodaCloud.origin(to.server)
                    val http = CloudHttp(origin).also { http = it }
                    val join = if (to.code != null) CloudCore.call("mailbox.join", "code" to to.code)
                        else CloudCore.call("mailbox.join", "mailbox_id" to to.scannedMailbox)
                    token = join.optString("token")
                    val answer = http.send("POST", "/v1/pairing/join", CloudCore.bytes(join, "body"))
                    val joined = CloudCore.call("mailbox.join_read", "body" to CloudCore.b64(answer))
                    // A QR code's mailbox must be the one joined (pairing.md, "Join").
                    if (to.scannedMailbox != null && joined.optString("mailbox_id") != to.scannedMailbox) {
                        throw CloudCore.Failure("conflict", "The server joined a different pairing. Start again.")
                    }
                    mailbox = joined.optString("mailbox_url")
                    val started = CloudCore.call(
                        "pair.new", "origin" to origin,
                        "mailbox_id" to joined.optString("mailbox_id"), "now_ms" to CloudCore.nowMs,
                    )
                    pair = started.optLong("pair").takeIf { started.has("pair") }
                    handle(started)
                }
                readMessages()
            } catch (e: Exception) {
                fail(e)
            }
        }
    }

    // MARK: The person

    /** The digits match: go on. */
    fun confirm() {
        val comparing = _phase.value as? Phase.Comparing ?: return
        val pair = pair ?: return
        _phase.value = Phase.Waiting(comparing.digits)
        scope.launch {
            try {
                KodaCloud.onService { handle(CloudCore.call("pair.confirm", "pair" to pair, "now_ms" to CloudCore.nowMs)) }
            } catch (e: Exception) {
                fail(e)
            }
        }
    }

    /** The digits don't match, or the person gave up. */
    fun cancel() {
        loop?.cancel()
        pair?.let { runCatching { CloudCore.call("pair.cancel", "pair" to it) } }
        if (!isFinished) _phase.value = Phase.Failed("Pairing was cancelled.")
        closeMailbox()
        closePair()
    }

    // MARK: Messages

    private suspend fun readMessages() {
        val http = http ?: return
        val deadline = System.currentTimeMillis() + 10 * 60_000
        while (scope.isActive && !isFinished && System.currentTimeMillis() < deadline) {
            val page = http.send("GET", "/v1/pairing/$mailbox/messages?after=$seen", token = token)
            val read = CloudCore.call("mailbox.messages_read", "body" to CloudCore.b64(page))
            val messages = read.optJSONArray("messages") ?: continue
            for (i in 0 until messages.length()) {
                val message = messages.optJSONObject(i) ?: continue
                seen = message.optLong("n", seen)
                val pair = pair ?: continue
                val body = message.optString("body").takeIf { it.isNotEmpty() } ?: continue
                KodaCloud.onService {
                    handle(CloudCore.call("pair.receive", "pair" to pair, "body" to body, "now_ms" to CloudCore.nowMs))
                }
                if (isFinished) return
            }
        }
        if (!isFinished) throw CloudCore.Failure("ended", "The code expired. Start again with a new one.")
    }

    /** Does what the client asked: post, show the digits, append the link, install the account. */
    private suspend fun handle(answer: JSONObject) {
        val pair = pair ?: return
        val http = http ?: return
        val outputs = answer.optJSONArray("outputs") ?: return
        for (i in 0 until outputs.length()) {
            val output = outputs.optJSONObject(i) ?: continue
            when (output.optString("type")) {
                "post" -> {
                    val post = CloudCore.call("mailbox.post", "seq" to output.optLong("seq"), "message" to output.optString("body"))
                    http.send("PUT", "/v1/pairing/$mailbox/messages", CloudCore.bytes(post, "body"), token)
                }
                "digits" -> {
                    val digits = output.optString("digits")
                    if (_phase.value !is Phase.Waiting) _phase.value = Phase.Comparing(digits)
                }
                "append" -> {
                    _phase.value = Phase.Finishing
                    val origin = KodaCloud.origin ?: throw CloudCore.Failure("malformed", "No account")
                    try {
                        http.send("POST", "/v1/chain", CloudCore.bytes(output, "body"), KodaCloud.session(origin))
                    } catch (e: CloudHttp.Failure) {
                        if (e.code != "chain_conflict") throw e
                        runCatching { CloudCore.call("pair.append_refused", "pair" to pair) }
                        throw CloudCore.Failure("conflict", "The account changed while pairing. Start again.")
                    }
                    handle(CloudCore.call("pair.appended", "pair" to pair, "now_ms" to CloudCore.nowMs))
                    KodaCloud.saveNow()
                }
                "fetch_chain" -> {
                    _phase.value = Phase.Finishing
                    val account = CloudCore.call("pair.account", "pair" to pair, "account_id" to output.optString("account_id"))
                    if (!account.has("account")) continue
                    val handle = account.optLong("account")
                    newAccount = handle
                    val session = KodaCloud.session(http.origin, handle)
                    // The chain and the key updates after the link adding this device (keys.md).
                    KodaCloud.fetchChain(handle, http.origin, session)
                    handle(CloudCore.call("pair.chain_fetched", "pair" to pair, "now_ms" to CloudCore.nowMs))
                }
                "install" -> {
                    // The account is this device's now: keep it before saying so.
                    val account = newAccount ?: continue
                    KodaCloud.adoptPaired(account)
                    handle(CloudCore.call("pair.installed", "pair" to pair, "now_ms" to CloudCore.nowMs))
                    _phase.value = Phase.Done
                    closePair()
                    // Holding the account's keys now, it can seal its own name into the chain.
                    KodaCloud.nameThisDevice()
                }
                "done" -> {
                    _phase.value = Phase.Done
                    KodaCloud.refreshInfo()
                    KodaCloud.syncSoonFromPairing()
                    closeMailbox()
                    closePair()
                }
            }
        }
    }

    private fun fail(error: Exception) {
        if (error is kotlinx.coroutines.CancellationException || isFinished) return
        KLog.w("KodaCloud", "Pairing failed")
        _phase.value = Phase.Failed(
            (error as? CloudHttp.Failure)?.friendly ?: error.message ?: "Pairing stopped unexpectedly."
        )
        val pair = pair
        scope.launch {
            KodaCloud.onService {
                if (pair != null && role == Role.ADD_DEVICE) {
                    val status = runCatching { CloudCore.call("pair.status", "pair" to pair, "now_ms" to CloudCore.nowMs) }.getOrNull()
                    // Appended but never confirmed: it is in the device list, where it can be removed.
                    if (status?.has("unconfirmed_device") == true && !status.isNull("unconfirmed_device")) KodaCloud.refreshInfo()
                }
                val account = newAccount
                if (account != null && KodaCloud.accountHandle != account) {
                    runCatching { CloudCore.call("account.close", "account" to account) }
                }
            }
            closeMailbox()
            closePair()
        }
    }

    private fun closeMailbox() {
        val http = http ?: return
        if (mailbox.isEmpty()) return
        val path = "/v1/pairing/$mailbox"
        val token = token
        mailbox = ""
        CoroutineScope(Dispatchers.IO).launch { runCatching { http.send("DELETE", path, token = token) } }
    }

    private fun closePair() {
        pair?.let { runCatching { CloudCore.call("pair.close", "pair" to it) } }
        pair = null
    }

    /** The sheet went away: stop reading the mailbox, and give up if it wasn't finished. */
    fun dispose() {
        if (!isFinished) cancel()
        scope.cancel()
    }
}
