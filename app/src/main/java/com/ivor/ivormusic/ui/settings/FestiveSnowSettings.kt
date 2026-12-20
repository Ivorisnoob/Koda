package com.ivor.ivormusic.ui.settings

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Redeem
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
import com.ivor.ivormusic.data.AppIconStyleStore
import com.ivor.ivormusic.data.ThemePreferences
import com.ivor.ivormusic.ui.festive.FestiveSeason
import java.time.LocalDate

/**
 * Festive snow: whether it falls on Home in the holiday season, and whether
 * it follows the phone's lean. The Christmas app icon has a switch here too,
 * as on the iPhone, where it sits in Settings -> Christmas.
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
    val launcherIcon by prefs.appIcon.collectAsState()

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
            SettingsSection(title = stringResource(R.string.festive_icon_section)) {
                SettingsCard {
                    SettingsToggleRow(
                        icon = Icons.Rounded.Redeem,
                        title = stringResource(R.string.festive_icon_toggle),
                        subtitle = stringResource(R.string.festive_icon_toggle_sub),
                        enabled = launcherIcon == AppIcon.CHRISTMAS.id,
                        onToggle = { on -> setChristmasIcon(context, prefs, on) }
                    )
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

/**
 * Puts the Christmas icon on the launcher, or takes it off again.
 *
 * Turning it on remembers what it replaced - the preset, and the saved style
 * standing in for the mark if there was one - and turning it off puts exactly
 * that back, the saved style through its nearest preset as the App icon page
 * applies it. Someone who picked Crimson in October gets Crimson back in
 * January, not Classic. The App icon page remembers the same way when
 * Christmas is chosen there, and forgets when anything else is. Nothing is
 * written unless PackageManager took the change, the rule
 * `AppIconManager.applyIcon` exists to enforce.
 */
private fun setChristmasIcon(context: Context, prefs: ThemePreferences, on: Boolean) {
    val styles = AppIconStyleStore(context)
    val current = AppIcon.fromId(prefs.appIcon.value)
    val applied = if (on) {
        if (current == AppIcon.CHRISTMAS) return
        AppIconManager.applyIcon(context, AppIcon.CHRISTMAS).also { ok ->
            if (ok) {
                prefs.setIconBeforeChristmas(current.id, styles.activeStyleId.value)
                prefs.setAppIcon(AppIcon.CHRISTMAS.id)
                styles.setActive(null)
            }
        }
    } else {
        if (current != AppIcon.CHRISTMAS) return
        val (presetId, styleId) = prefs.getIconBeforeChristmas()
        // A style deleted since is skipped rather than resurrected.
        val style = styles.styles.value.firstOrNull { it.id == styleId }
        val back = style?.toIconStyle()?.nearestPreset()
            ?: AppIcon.fromId(presetId).takeUnless { it == AppIcon.CHRISTMAS }
            ?: AppIcon.DEFAULT
        AppIconManager.applyIcon(context, back).also { ok ->
            if (ok) {
                prefs.setAppIcon(back.id)
                styles.setActive(style?.id)
                prefs.setIconBeforeChristmas(null, null)
            }
        }
    }
    Toast.makeText(
        context,
        context.getString(
            if (applied) R.string.app_icon_applied_notice else R.string.app_icon_apply_failed
        ),
        Toast.LENGTH_SHORT
    ).show()
}
