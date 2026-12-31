package com.ivor.ivormusic.ui.profile

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.ivor.ivormusic.R
import com.ivor.ivormusic.data.Profile
import com.ivor.ivormusic.data.ProfileManager

/** The profile's name to show. One nobody has named is stored as "No account", which reads as something missing. */
@Composable
internal fun Profile.shownName(): String =
    name.takeIf { it.isNotBlank() && it != ProfileManager.DEFAULT_LOCAL_NAME } ?: stringResource(R.string.profile_unnamed)
