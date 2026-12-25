package com.ivor.ivormusic.ui.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Science
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.ThemePreferences

/**
 * Features being tried out in the open. Each is off until it is switched on
 * here, and the note above them says plainly that one may never ship: a
 * feature on this page is a question, not a promise. One that stays moves to
 * the page it belongs on, and one that does not is taken out.
 */
@Composable
internal fun BetaFeaturesPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { ThemePreferences(context) }
    val navigation by prefs.homeNavigation.collectAsState()
    val standardBar by prefs.nonExpressiveNavigationBar.collectAsState()

    SettingsDetailScaffold(title = stringResource(R.string.beta_title), onBack = onBack) {
        item {
            SettingsNotice(icon = Icons.Rounded.Science, text = stringResource(R.string.beta_note))
        }
        item {
            SettingsCard {
                SettingsToggleRow(
                    icon = Icons.Rounded.Dashboard,
                    title = stringResource(R.string.beta_liquid_nav),
                    subtitle = stringResource(
                        if (standardBar) R.string.beta_liquid_nav_unavailable else R.string.beta_liquid_nav_sub
                    ),
                    enabled = navigation.joinsMiniPlayer && !standardBar,
                    onToggle = { prefs.setHomeNavigation(navigation.copy(joinsMiniPlayer = it)) },
                    available = !standardBar
                )
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

/** How many beta features are on, for the row that opens the page. */
@Composable
internal fun betaFeaturesSummary(): String {
    val context = LocalContext.current
    val navigation by remember(context) { ThemePreferences(context) }.homeNavigation.collectAsState()
    val on = listOf(navigation.joinsMiniPlayer).count { it }
    return if (on == 0) stringResource(R.string.beta_summary_off) else stringResource(R.string.beta_summary_on, on)
}
