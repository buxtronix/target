package net.cactii.target.data

import org.junit.Assert.assertEquals
import org.junit.Test

class DictClientTest {
    @Test fun reflowJoinsWrappedLinesAndKeepsSenses() {
        val raw = """
            Thorn \Thorn\, n. [AS. thorn; akin to OS. & OFries.
               thorn, D. doorn.]
               1. A hard and sharp-pointed projection from a woody stem;
                  usually, a branch so transformed; a spine.
                  [1913 Webster]

               2. (Bot.) Any shrub or small tree which bears thorns.
        """.trimIndent()
        assertEquals(
            "Thorn \\Thorn\\, n. [AS. thorn; akin to OS. & OFries. thorn, D. doorn.]\n\n" +
                "1. A hard and sharp-pointed projection from a woody stem; usually, a branch so transformed; a spine. [1913 Webster]\n\n" +
                "2. (Bot.) Any shrub or small tree which bears thorns.",
            DictClient.reflow(raw),
        )
    }
}
