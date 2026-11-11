package net.cactii.target.data

import java.nio.file.Files
import net.cactii.target.game.GameState
import net.cactii.target.game.Puzzle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DailyStoreTest {
    private val dir = Files.createTempDirectory("target").toFile().apply { deleteOnExit() }
    private val game = GameState(Puzzle("MOMENTOUS", "MNETSOUOM", listOf("MESON"), source = "daily:easy:11"))

    @Test fun savesAndPrunes() {
        val store = DailyStore(dir, "target_daily")
        for (key in listOf("3-easy", "4-easy", "11-easy")) store.save(key, game)
        assertEquals(game, store.load("11-easy"))
        store.deleteIf { (it.substringBefore('-').toIntOrNull() ?: 0) < 4 }
        assertNull(store.load("3-easy"))
        assertEquals(game, store.load("4-easy"))
        assertEquals(game, store.load("11-easy"))
        // The newspaper store in its own directory is untouched by the other's pruning.
        val smh = DailyStore(dir, "daily")
        smh.save("2026-11-10", game)
        store.keepOnly(emptyList())
        assertEquals(game, smh.load("2026-11-10"))
    }
}
