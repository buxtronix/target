package net.cactii.target.data

import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread
import net.cactii.target.game.GameState
import net.cactii.target.game.Puzzle
import net.cactii.target.game.SaveFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
        // No temporary files left behind. (Loading gave the random game its own kept file.)
        assertEquals(emptyList<String>(), dir.walkTopDown().filter { it.name.endsWith(".tmp") }.map { it.name }.toList())
        assertTrue(java.io.File(dir, "savedgame").exists())
    }

    private val dir = Files.createTempDirectory("target").toFile().apply { deleteOnExit() }
    private var now = 1_700_000_000_000L
    private fun store() = SaveStore(dir) { now += 1000; now }

    private fun random(word: String = "NORTHWEST", found: Int = 0, finished: Boolean = false) =
        GameState(
            Puzzle(word, word.reversed(), (1..10).map { "W$it" }),
            playerWords = (1..found).map { "W$it" },
            finished = finished,
        )

    private fun daily(n: Int) = GameState(Puzzle("NORTHWEST", "TSEWHONRT", listOf("NORTH"), source = "daily:$n"))

    private fun file(name: String) = java.io.File(dir, name)

    @Test fun savedGamesFromEarlierVersionsBecomeLockedAndTheCurrentGameIsKept() {
        val current = random(found = 3)
        file("savedgame").writeText(SaveFormat.encode(current))
        file("savedgame_0").writeText(SaveFormat.encode(random("HIRELINGS", found = 1)))
        file("savedgame_1").writeText(SaveFormat.encode(random("SPARKLING", finished = true)))

        val s = store()
        assertEquals(current, s.loadCurrent())
        val home = s.home!!
        assertTrue(home.startsWith("recent/"))
        assertEquals(SaveFormat.encode(current), file(home).readText())
        val kept = s.kept()
        assertEquals(setOf("savedgame_0", "savedgame_1"), kept.map { it.key }.toSet())
        assertTrue(kept.all { it.locked })
        // Unfinished first.
        assertEquals("HIRELINGS", kept.first().state.puzzle.word)
        // A fresh store (the next start) finds the same home.
        assertEquals(home, store().also { it.loadCurrent() }.home)
    }

    @Test fun randomGamesStillSaveInThe1xFormat() {
        val s = store()
        val game = random(found = 2)
        s.startRandom(game)
        assertEquals(SaveFormat.encode(game), file("savedgame").readText())
        assertEquals(SaveFormat.encode(game), file(s.home!!).readText())
        assertFalse(file("savedgame").readText().contains("@@META@@"))
    }

    @Test fun keepsTheFiveMostRecentUnfinishedRandomGames() {
        val s = store()
        val words = listOf("NORTHWEST", "HIRELINGS", "SPARKLING", "BLUEBERRY", "CHAMPIONS")
        for (w in words) assertEquals(emptyList<KeptGame>(), s.startRandom(random(w)))
        assertEquals(4, s.kept().size)
        val dropped = s.startRandom(random("DANGEROUS"))
        assertEquals(listOf("NORTHWEST"), dropped.map { it.state.puzzle.word })
        assertEquals(words.drop(1).reversed(), s.kept().map { it.state.puzzle.word })
    }

    @Test fun lockedGamesDontCountTowardsTheFive() {
        val s = store()
        s.startRandom(random("NORTHWEST"))
        s.lock(s.home!!)
        for (w in listOf("HIRELINGS", "SPARKLING", "BLUEBERRY", "CHAMPIONS", "DANGEROUS")) {
            assertEquals(emptyList<KeptGame>(), s.startRandom(random(w)))
        }
        assertEquals(5, s.kept().size)
        assertTrue(s.kept().single { it.state.puzzle.word == "NORTHWEST" }.locked)
    }

    @Test fun aFinishedUnlockedGameIsDroppedWhenAnotherIsOpened() {
        val s = store()
        s.startRandom(random("NORTHWEST"))
        val first = s.home!!
        s.saveCurrent(random("NORTHWEST", finished = true))
        s.switchTo(daily(3), null)
        assertNull(s.home)
        assertFalse(file(first).exists())
        assertEquals(emptyList<KeptGame>(), s.kept())
    }

    @Test fun aFinishedLockedGameIsKept() {
        val s = store()
        s.startRandom(random("NORTHWEST"))
        val locked = s.lock(s.home!!)
        assertEquals(locked, s.home)
        s.saveCurrent(random("NORTHWEST", finished = true))
        s.startRandom(random("HIRELINGS"))
        assertEquals(listOf(locked), s.kept().map { it.key })
        assertTrue(s.kept().single().state.finished)
    }

    @Test fun savesGoToTheCurrentGamesFile() {
        val s = store()
        s.startRandom(random("NORTHWEST"))
        val first = s.home!!
        s.startRandom(random("HIRELINGS"))
        val (state, _) = s.open(first)!!
        assertEquals("NORTHWEST", state.puzzle.word)
        s.saveCurrent(random("NORTHWEST", found = 4))
        assertEquals(4, SaveFormat.decode(file(first).readText())!!.playerWords.size)
        assertEquals(listOf("HIRELINGS"), s.kept().map { it.state.puzzle.word })
    }

    @Test fun unlockingMakesAGameTheMostRecentAndCanDropTheOldest() {
        val s = store()
        s.startRandom(random("NORTHWEST"))
        val locked = s.lock(s.home!!)
        for (w in listOf("HIRELINGS", "SPARKLING", "BLUEBERRY", "CHAMPIONS", "DANGEROUS")) s.startRandom(random(w))
        val (key, dropped) = s.unlock(locked)!!
        assertTrue(key.startsWith("recent/"))
        assertEquals(listOf("HIRELINGS"), dropped.map { it.state.puzzle.word })
        assertEquals("NORTHWEST", s.kept().first().state.puzzle.word)
    }

    @Test fun onlyRandomGamesCanBeUnlocked() {
        file("savedgame_0").writeText(SaveFormat.encode(daily(5)))
        assertNull(store().unlock("savedgame_0"))
        assertTrue(file("savedgame_0").exists())
    }

    @Test fun aLockedDailyIsItsOwnGame() {
        file("savedgame_0").writeText(SaveFormat.encode(daily(5)))
        val s = store()
        s.open("savedgame_0")
        assertEquals("savedgame_0", s.home)
        assertEquals("savedgame_0", store().also { it.loadCurrent() }.home)
    }

    @Test fun aCurrentGameFromAnotherVersionIsAdopted() {
        val s = store()
        s.startRandom(random("NORTHWEST", found = 2))
        val first = s.home!!
        // An older version replaced the current game without knowing about the home file.
        file("savedgame").writeText(SaveFormat.encode(random("HIRELINGS")))
        val s2 = store()
        assertEquals("HIRELINGS", s2.loadCurrent()!!.puzzle.word)
        assertTrue(s2.home != first)
        assertEquals(2, SaveFormat.decode(file(first).readText())!!.playerWords.size)
        assertEquals(listOf("NORTHWEST"), s2.kept().map { it.state.puzzle.word })
    }

    @Test fun aShuffledGridIsTheSamePuzzle() {
        val s = store()
        val game = random("NORTHWEST")
        s.startRandom(game)
        file("savedgame").writeText(SaveFormat.encode(game.copy(puzzle = game.puzzle.shuffled())))
        val home = s.home
        assertEquals(home, store().also { it.loadCurrent() }.home)
    }

    @Test fun deleteCanBeUndone() {
        val s = store()
        s.startRandom(random("NORTHWEST"))
        val first = s.home!!
        s.startRandom(random("HIRELINGS"))
        assertNull(s.delete(s.home!!))
        val text = s.delete(first)
        assertNotNull(text)
        assertEquals(emptyList<KeptGame>(), s.kept())
        s.undoDelete(first, text!!)
        assertEquals(listOf(first), s.kept().map { it.key })
    }

    @Test fun noCurrentGameClearsTheHome() {
        val s = store()
        s.startRandom(random())
        file("savedgame").delete()
        val s2 = store()
        assertNull(s2.loadCurrent())
        assertNull(s2.home)
    }
}
