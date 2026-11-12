package net.cactii.target.data

import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread
import net.cactii.target.game.GameState
import net.cactii.target.game.Puzzle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SaveStoreTest {
    /** Saves from two threads at once, as the queue and the final save on close can; the file must stay readable. */
    @Test fun overlappingSavesLeaveAReadableGame() {
        val dir = Files.createTempDirectory("target").toFile().apply { deleteOnExit() }
        val store = SaveStore(dir)
        val puzzle = Puzzle("NORTHWEST", "TSEWHONRT", (1..400).map { "WORD$it" })
        val games = (0 until 2).map { n -> GameState(puzzle, playerWords = (1..n * 200).map { "WORD$it" }) }
        repeat(50) {
            val start = CountDownLatch(1)
            val threads = games.map { g -> thread { start.await(); repeat(5) { store.saveCurrent(g) } } }
            start.countDown()
            threads.forEach { it.join() }
            val loaded = store.loadCurrent()
            assertTrue("save is readable and whole", loaded in games)
        }
        assertEquals(setOf("savedgame"), dir.list()!!.toSet())
    }
}
