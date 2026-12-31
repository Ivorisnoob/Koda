package com.ivor.ivormusic.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ToggleButtonColors
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable

/**
 * A connected group that switches what a page shows: Library's tabs, Search's
 * kinds. The chosen one takes the palette's second colour, so where you are never
 * looks like the button to press. On a card use `settingsChoiceButtonColors`,
 * whose unselected fill isn't the card's own.
 */
@Composable
internal fun pageChoiceColors(): ToggleButtonColors = ToggleButtonDefaults.colors(
    containerColor = MaterialTheme.colorScheme.surfaceContainer,
    contentColor = MaterialTheme.colorScheme.onSurface,
    checkedContainerColor = MaterialTheme.colorScheme.tertiary,
    checkedContentColor = MaterialTheme.colorScheme.onTertiary
)
