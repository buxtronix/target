package net.cactii.target.data

import android.util.Log
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.cactii.target.game.Puzzle
import net.cactii.target.game.SmhPuzzle

sealed interface DailyFetch {
    data class Found(val puzzle: Puzzle) : DailyFetch
    /** SMH has no puzzle for that date. */
    data object NotPublished : DailyFetch
    /** The page loaded but didn't contain a puzzle we could read; the site may have changed. */
    data object Unreadable : DailyFetch
    data object NetworkError : DailyFetch
}

/** Downloads one day's Target Time page from smh.com.au. */
object SmhClient {
    private const val USER_AGENT = "Target/2.0 (Android; +https://github.com/buxtronix/target)"

    suspend fun fetch(date: String): DailyFetch = withContext(Dispatchers.IO) {
        val connection = URL(SmhPuzzle.url(date)).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.setRequestProperty("User-Agent", USER_AGENT)
            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND) return@withContext DailyFetch.NotPublished
            if (code != HttpURLConnection.HTTP_OK) {
                Log.w("Target", "SMH returned $code for $date")
                return@withContext DailyFetch.NetworkError
            }
            val html = connection.inputStream.bufferedReader().use { it.readText() }
            SmhPuzzle.parse(html, date)?.let(DailyFetch::Found) ?: DailyFetch.Unreadable
        } catch (e: IOException) {
            Log.w("Target", "Could not fetch SMH puzzle for $date: $e")
            DailyFetch.NetworkError
        } finally {
            connection.disconnect()
        }
    }
}
