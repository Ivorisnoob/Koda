package com.ivor.ivormusic.ui.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Science
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.ivor.ivormusic.R

/**
 * Features being tried out in the open. Each is off until it is switched on
 * here, and the note above them says plainly that one may never ship: a
 * feature on this page is a question, not a promise. One that stays moves to
 * the page it belongs on, and one that does not is taken out.
 *
 * Nothing is being tried at the moment, so Settings does not list the page
 * (`SettingsGroup.APP`) or find it in search. The next feature puts both back.
 */
@Composable
internal fun BetaFeaturesPage(onBack: () -> Unit) {
    SettingsDetailScaffold(title = stringResource(R.string.beta_title), onBack = onBack) {
        item {
            SettingsNotice(icon = Icons.Rounded.Science, text = stringResource(R.string.beta_note))
        }
    }
}

/** How many beta features are on, for the row that opens the page. */
@Composable
internal fun betaFeaturesSummary(): String = stringResource(R.string.beta_summary_off)
