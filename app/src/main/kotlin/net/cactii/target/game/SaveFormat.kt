package net.cactii.target.game

/**
 * The saved-game text format, unchanged since 1.x so existing saves still load:
 *
 *     active | inactive
 *     <total time, tenths of a second>
 *     <remaining time, tenths of a second>
 *     <nine-letter word>
 *     <grid letters>
 *     <valid word>...
 *     @@PLAYERWORDS@@
 *     <player word>...
 *     [@@META@@                  (2.0+, newspaper and daily puzzles only)
 *      targets=Average:16,Good:20,...
 *      date=yyyy-MM-dd
 *      source=daily:medium:72]
 *
 * Untimed games store zero for both times. A timed game keeps its total even
 * once finished, so it can still say whether time ran out.
 */
object SaveFormat {
    private const val PLAYER_WORDS_MARKER = "@@PLAYERWORDS@@"
    private const val META_MARKER = "@@META@@"

    fun encode(state: GameState): String = buildString {
        appendLine(if (state.finished) "inactive" else "active")
        appendLine(if (state.timed) state.totalMs / 100 else 0)
        appendLine(if (state.timed) state.remainingMs / 100 else 0)
        appendLine(state.puzzle.word)
        appendLine(state.puzzle.letters)
        state.puzzle.validWords.forEach(::appendLine)
        appendLine(PLAYER_WORDS_MARKER)
        state.playerWords.forEach(::appendLine)
        val p = state.puzzle
        if (p.customTargets != null || p.date != null || p.source != null) {
            appendLine(META_MARKER)
            p.customTargets?.let { t -> appendLine("targets=" + t.joinToString(",") { "${it.label}:${it.words}" }) }
            p.date?.let { appendLine("date=$it") }
            p.source?.let { appendLine("source=$it") }
        }
    }

    /** Parses a saved game, or returns null if it isn't a valid one. */
    fun decode(text: String): GameState? {
        val lines = text.lines().map(String::trim)
        if (lines.size < 6) return null
        val active = when (lines[0]) {
            "active" -> true
            "inactive" -> false
            else -> return null
        }
        val totalTenths = lines[1].toLongOrNull() ?: return null
        val remainingTenths = lines[2].toLongOrNull() ?: return null
        val word = lines[3]
        val letters = lines[4]
        if (word.length != 9 || letters.length != 9) return null

        val meta = lines.indexOf(META_MARKER)
        val metaLines = if (meta >= 0) lines.drop(meta + 1) else emptyList()
        val rest = (if (meta >= 0) lines.take(meta) else lines).drop(5)
        val marker = rest.indexOf(PLAYER_WORDS_MARKER)
        val validWords = (if (marker >= 0) rest.take(marker) else rest).filter(String::isNotEmpty)
        val playerWords = if (marker >= 0) rest.drop(marker + 1).filter(String::isNotEmpty) else emptyList()
        if (validWords.isEmpty()) return null

        // Untimed games store a zero total; a timed game that ran out keeps its total.
        val timed = totalTenths > 0
        return GameState(
            puzzle = Puzzle(
                word, letters, validWords, parseTargets(metaLines),
                date = metaValue(metaLines, "date"),
                source = metaValue(metaLines, "source"),
            ),
            playerWords = playerWords.distinct(),
            finished = !active,
            timed = timed,
            totalMs = if (timed) totalTenths * 100 else 0,
            remainingMs = if (timed) remainingTenths * 100 else 0,
        )
    }

    private fun metaValue(lines: List<String>, key: String): String? =
        lines.firstOrNull { it.startsWith("$key=") }?.substringAfter('=')?.takeIf(String::isNotEmpty)

    private fun parseTargets(lines: List<String>): List<Target>? =
        metaValue(lines, "targets")?.split(',')?.mapNotNull { entry ->
            val label = entry.substringBeforeLast(':', "")
            val words = entry.substringAfterLast(':').toIntOrNull()
            if (label.isEmpty() || words == null) null else Target(label, words)
        }?.takeIf(List<Target>::isNotEmpty)
}
