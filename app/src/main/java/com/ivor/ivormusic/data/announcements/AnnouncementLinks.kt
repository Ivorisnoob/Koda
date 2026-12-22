package com.ivor.ivormusic.data.announcements

/**
 * Where announcements are read from, and how the addresses inside them resolve.
 *
 * **Always the `main` branch, never `beta`.** `beta` is where work lands first
 * and testers follow it; an entry is for everyone, so it is published by being
 * on the branch releases are cut from. The branch is a constant here rather
 * than a setting so no build can be pointed at a draft by accident.
 */
object AnnouncementLinks {

    const val BRANCH = "main"
    const val FILE = "announcements.md"

    /** `https://raw.githubusercontent.com/<owner>/<repo>/main/`: no API, so no API rate limit. */
    fun rawBase(repoPath: String): String = "https://raw.githubusercontent.com/${repoPath.trim('/')}/$BRANCH/"

    fun feedUrl(repoPath: String): String = rawBase(repoPath) + FILE

    /**
     * An address from the file, made absolute: https as written, or a path in
     * the repository (`announcements/christmas.png`) read from `main`. Null for
     * anything else, plain http included: a picture fetched in the clear would
     * tell the network what the reader opened.
     */
    fun resolve(repoPath: String, value: String): String? {
        val text = value.trim()
        if (text.isEmpty()) return null
        if (text.startsWith("https://", ignoreCase = true)) return text.takeIf { ' ' !in it }
        if (SCHEME.containsMatchIn(text)) return null
        val path = text.removePrefix("./").trimStart('/')
        if (path.isEmpty() || path.split('/').any { it == ".." || it.isEmpty() } || ' ' in path) return null
        return rawBase(repoPath) + path
    }

    fun isUsableImage(value: String): Boolean = resolve("owner/repo", value) != null

    /** A button opens a page, so it must be a full https address. */
    fun isUsableLink(value: String): Boolean = value.trim().startsWith("https://", ignoreCase = true) && ' ' !in value.trim()

    private val SCHEME = Regex("^[A-Za-z][A-Za-z0-9+.-]*:")
}
