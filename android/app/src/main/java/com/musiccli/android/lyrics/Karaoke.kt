package com.musiccli.android.lyrics

import kotlin.math.max

enum class WordState { Sung, Active, Ahead }

data class WordPart(val text: String, val state: WordState)

/** Approximate terminal cell width: CJK/fullwidth ranges count as 2, everything else as 1. */
fun textCells(s: String): Int {
    var cells = 0
    var i = 0
    while (i < s.length) {
        val cp = s.codePointAt(i)
        i += Character.charCount(cp)
        cells += if (isWideCodePoint(cp)) 2 else 1
    }
    return cells
}

private fun isWideCodePoint(cp: Int): Boolean = when (cp) {
    in 0x1100..0x115F,
    in 0x2E80..0x303E,
    in 0x3041..0x33FF,
    in 0x3400..0x4DBF,
    in 0x4E00..0x9FFF,
    in 0xA000..0xA4CF,
    in 0xA960..0xA97F,
    in 0xAC00..0xD7A3,
    in 0xF900..0xFAFF,
    in 0xFE10..0xFE19,
    in 0xFE30..0xFE6F,
    in 0xFF00..0xFF60,
    in 0xFFE0..0xFFE6,
    in 0x1F200..0x1F2FF,
    in 0x20000..0x3FFFD,
    -> true
    else -> false
}

fun lineProgress(
    posMs: Long,
    startMs: Long,
    nextStartMs: Long?,
    trackDurationMs: Long?,
): Float {
    val rawEnd = nextStartMs ?: trackDurationMs ?: (startMs + 3500L)
    val end = max(rawEnd, startMs + 400L)
    val effective = (end - startMs).coerceIn(400L, 7500L)
    return ((posMs - startMs).toDouble() / effective.toDouble()).toFloat().coerceIn(0f, 0.9999f)
}

fun activeWordIndex(words: List<String>, progress: Float): Int {
    if (words.isEmpty()) return -1
    var total = 0.0
    for (word in words) total += max(textCells(word), 1) + 1.2
    val target = progress.coerceIn(0f, 1f) * total
    var acc = 0.0
    for (i in words.indices) {
        acc += max(textCells(words[i]), 1) + 1.2
        if (target < acc) return i
    }
    return words.lastIndex
}

fun wordParts(lineText: String, progress: Float): List<WordPart> {
    val trimmed = lineText.trim()
    if (trimmed.isEmpty()) return emptyList()
    val words = trimmed.split(Regex("\\s+"))
    val active = activeWordIndex(words, progress)
    return words.mapIndexed { i, word ->
        val state = when {
            i < active -> WordState.Sung
            i == active -> WordState.Active
            else -> WordState.Ahead
        }
        WordPart(word, state)
    }
}
