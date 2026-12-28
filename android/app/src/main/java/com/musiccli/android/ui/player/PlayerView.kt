package com.musiccli.android.ui.player

import java.util.Locale

/** Player screen layout; cycles in desktop order. */
enum class PlayerView(val label: String) {
    CoverLyrics("обложка+караоке"),
    SideLyrics("обложка|текст"),
    CoverOnly("обложка"),
    Split("split");

    fun next(): PlayerView = entries[(ordinal + 1) % entries.size]
}

/** Desktop m:ss duration text; unknown/negative values render as 0:00. */
fun formatPlayerTime(ms: Long): String {
    val totalSeconds = ms.coerceAtLeast(0L) / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.ROOT, "%d:%02d", minutes, seconds)
}
