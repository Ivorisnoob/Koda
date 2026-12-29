package com.ivor.ivormusic.data

/** The tab Koda opens on. The [id]s are stored and frozen. */
enum class StartTab(val id: String) {
    /** Wherever the user was last, which is how Koda has always opened. */
    LAST("last"),
    HOME("home"),
    SEARCH("search"),
    LIBRARY("library");

    companion object {
        fun fromId(id: String?): StartTab = entries.firstOrNull { it.id == id } ?: LAST
    }
}

/** The mode Koda opens in. The [id]s are stored and frozen. */
enum class StartMode(val id: String) {
    LAST("last"),
    MUSIC("music"),
    VIDEO("video");

    companion object {
        fun fromId(id: String?): StartMode = entries.firstOrNull { it.id == id } ?: LAST
    }
}

/**
 * When the navigation bar names its tabs. [AUTO] is each bar's own habit: the
 * floating bar names only the open tab and the standard bar names them all.
 * The [id]s are stored and frozen.
 */
enum class NavTabLabels(val id: String) {
    AUTO("auto"),
    ALWAYS("always"),
    SELECTED("selected"),
    NEVER("never");

    companion object {
        fun fromId(id: String?): NavTabLabels = entries.firstOrNull { it.id == id } ?: AUTO
    }
}

/**
 * How Koda opens and how its navigation bar behaves, as one snapshot. The
 * defaults are the app as it shipped before any of this was a setting, except
 * the liquid navigation bar, which is on because testers liked it.
 */
data class HomeNavigationCustomization(
    val startTab: StartTab = StartTab.LAST,
    val startMode: StartMode = StartMode.LAST,
    val tabLabels: NavTabLabels = NavTabLabels.AUTO,
    /** Whether the floating navigation bar slides away as a page scrolls. */
    val barHidesOnScroll: Boolean = true,
    /**
     * The liquid navigation bar: the floating bar and the music mini player
     * as one shape (`HomeDock`).
     */
    val joinsMiniPlayer: Boolean = true,
    /** The greeting beside the profile picture on the Home top bar. */
    val showGreeting: Boolean = true,
    /** The song names circling the Your Mix covers on Classic Home. */
    val mixNames: Boolean = true,
    /**
     * Keep the downloads button on the Home top bar. Off, it appears only
     * while something is downloading.
     */
    val alwaysShowDownloads: Boolean = false,
    /**
     * Focus the search field and raise the keyboard when the Search tab
     * opens. Off, the tab opens on its suggestions and history, and a tap on
     * the field brings the keyboard.
     */
    val searchOpensKeyboard: Boolean = true,
    /** Music Home sections switched off (#373). Your playlists always stays. */
    val hiddenHomeSections: Set<HomeSection> = emptySet(),
    /**
     * Library tabs switched off, by [com.ivor.ivormusic.ui.library.LibraryTab]
     * name. At least one always stays, and a single one leaves no tab strip.
     */
    val hiddenLibraryTabs: Set<String> = emptySet(),
) {
    fun shows(section: HomeSection): Boolean = section !in hiddenHomeSections
}

/**
 * The music Home sections someone can switch off. The [id]s are stored
 * and frozen.
 */
enum class HomeSection(val id: String) {
    SPEED_DIAL("speed_dial"),
    RECENT_ALBUMS("recent_albums"),
    ARTISTS("artists"),
    MIXES("mixes"),
    JUMP_BACK_IN("jump_back_in");

    companion object {
        fun fromIds(raw: String?): Set<HomeSection> = raw.orEmpty().split(',')
            .mapNotNullTo(LinkedHashSet()) { id -> entries.firstOrNull { it.id == id } }
    }
}
