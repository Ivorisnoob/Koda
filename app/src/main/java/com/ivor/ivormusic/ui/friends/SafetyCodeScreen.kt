package com.ivor.ivormusic.ui.friends

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ivor.ivormusic.R
import com.ivor.ivormusic.cloud.CloudFriends
import com.ivor.ivormusic.ui.cloud.CloudFormation
import com.ivor.ivormusic.ui.cloud.PairingQr
import com.ivor.ivormusic.ui.cloud.PairingScanScreen
import com.ivor.ivormusic.ui.cloud.SquaresField
import com.ivor.ivormusic.ui.cloud.canScanPairingCodes
import com.ivor.ivormusic.ui.settings.CloudConfirm
import com.ivor.ivormusic.ui.settings.SettingsDetailScaffold
import com.ivor.ivormusic.util.rememberKodaHaptics
import kotlinx.coroutines.launch

private data class Code(val digits: String, val qr: String)

/**
 * The safety code of this account and a friend's: the same sixty digits on
 * both phones when nobody sits between them. Scanning theirs is the easy way;
 * reading the digits aloud works from anywhere.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun SafetyCodeScreen(accountId: String, onBack: () -> Unit) {
    val state by CloudFriends.state.collectAsStateWithLifecycle()
    val friend = state.friends.friend(accountId)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberKodaHaptics()
    val name = friend?.name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.friends_someone)
    var code by remember { mutableStateOf<Code?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var differs by remember { mutableStateOf(false) }
    val verified = friend?.isVerified == true
    LeaveWithoutFriends(state, onBack)

    LaunchedEffect(accountId, state.isOpen, friend?.isForked) {
        code = try {
            CloudFriends.ask("safety_code", "account_id" to accountId).let { Code(it.optString("digits"), it.optString("qr")) }.takeIf { it.digits.isNotEmpty() }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }
    val qr = remember(code) { code?.qr?.takeIf { it.isNotEmpty() }?.let(PairingQr::of) }

    SettingsDetailScaffold(title = stringResource(R.string.friends_safety), onBack = onBack, itemSpacing = 12.dp) {
        item(key = "code") {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(36.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    SquaresField(
                        qr?.let { CloudFormation.Code(it) } ?: CloudFormation.Galaxy,
                        Modifier.widthIn(max = 320.dp).fillMaxWidth().height(280.dp), count = 1200, resting = 420,
                        description = stringResource(R.string.friends_safety_qr).takeIf { qr != null },
                    )
                    code?.digits?.let { digits ->
                        val groups = digits.chunked(5)
                        FlowRow(
                            // Read out a group at a time, not as one number of sixty digits.
                            Modifier.clearAndSetSemantics { contentDescription = groups.joinToString(", ") { it.toList().joinToString(" ") } },
                            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(4.dp), maxItemsInEachRow = 4,
                        ) {
                            groups.forEach { Text(it, style = MaterialTheme.typography.titleLarge, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }
        }
        item(key = "what") {
            Text(
                stringResource(if (verified) R.string.friends_safety_verified_body else R.string.friends_safety_body, name),
                Modifier.fillMaxWidth().padding(horizontal = 12.dp), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
            )
        }
        if (code != null) {
            if (canScanPairingCodes(context)) item(key = "scan") {
                FilledTonalButton(onClick = { scanning = true }, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)) {
                    Icon(Icons.Rounded.QrCodeScanner, null)
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.friends_scan_theirs), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
            item(key = "same") {
                WideButton(
                    stringResource(if (verified) R.string.friends_unverify else R.string.friends_safety_same),
                    if (verified) Icons.Rounded.Verified else Icons.Rounded.Check,
                ) {
                    haptics.confirm()
                    CloudFriends.send("set_verified", "account_id" to accountId, "verified" to !verified)
                }
            }
        }
    }

    if (scanning) PairingScanScreen(
        onFound = { scanned ->
            scanning = false
            scope.launch {
                val matches = try {
                    CloudFriends.act("check_safety_qr", "account_id" to accountId, "qr" to scanned).optBoolean("match")
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    false
                }
                if (matches) haptics.confirm() else differs = true
            }
        },
        onTypeInstead = { scanning = false }, onClose = { scanning = false },
        // Anyone's safety code: a different one must be told to differ, not be passed over.
        accepts = { it.trim().startsWith("koda-cloud://safety?") },
        hint = R.string.friends_safety_scan_hint, insteadLabel = R.string.friends_safety_digits_instead, refusedBody = R.string.friends_safety_scan_refused,
    )
    if (differs) CloudConfirm(
        Icons.Rounded.Warning, stringResource(R.string.friends_safety_differs), stringResource(R.string.friends_safety_differs_body, name),
        stringResource(R.string.cloud_ok), onDismiss = { differs = false }, onConfirm = { differs = false }, destructive = true, showCancel = false,
    )
}
