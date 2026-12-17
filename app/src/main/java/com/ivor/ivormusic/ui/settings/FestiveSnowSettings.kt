package com.ivor.ivormusic.ui.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.ScreenRotation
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
import com.ivor.ivormusic.ui.festive.FestiveSeason
import java.time.LocalDate

/**
 * Festive snow: whether it falls on Home in the holiday season, and whether
 * it follows the phone's lean.
 *
 * Reads and writes its own `ThemePreferences`, like the other newer
 * Customization pages; Home holds an instance of its own and follows the
 * stored values, so a switch here shows when Home is next in front.
 */
@Composable
internal fun FestiveSnowSettingsPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { ThemePreferences(context) }
    val snow by prefs.festiveSnow.collectAsState()
    val tilt by prefs.festiveSnowTilt.collectAsState()

    SettingsDetailScaffold(
        title = stringResource(R.string.festive_snow_title),
        onBack = onBack
    ) {
        item {
            SettingsSection(title = stringResource(R.string.festive_snow_section)) {
                SettingsCard {
                    SettingsToggleRow(
                        icon = Icons.Rounded.AcUnit,
                        title = stringResource(R.string.festive_snow_toggle),
                        subtitle = stringResource(R.string.festive_snow_toggle_sub),
                        enabled = snow,
                        onToggle = prefs::setFestiveSnow
                    )
                    // Tilt means nothing without snow, so it rests with it.
                    if (snow) {
                        SettingsToggleRow(
                            icon = Icons.Rounded.ScreenRotation,
                            title = stringResource(R.string.festive_snow_tilt),
                            subtitle = stringResource(R.string.festive_snow_tilt_sub),
                            enabled = tilt,
                            onToggle = prefs::setFestiveSnowTilt
                        )
                    }
                }
            }
        }

        item {
            SettingsNotice(
                icon = Icons.Rounded.Info,
                text = stringResource(R.string.festive_snow_how)
            )
            Spacer(Modifier.height(32.dp))
        }
    }
}

/** On, Off, or when it starts, for the row that opens this page. */
@Composable
internal fun festiveSnowSummary(): String {
    val context = LocalContext.current
    val snow by remember(context) { ThemePreferences(context) }.festiveSnow.collectAsState()
    return stringResource(
        when {
            !snow -> R.string.festive_snow_summary_off
            FestiveSeason.isOn(LocalDate.now()) -> R.string.festive_snow_summary_on
            else -> R.string.festive_snow_summary_later
        }
    )
}
