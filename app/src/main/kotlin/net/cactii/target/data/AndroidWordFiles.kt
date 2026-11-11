package net.cactii.target.data

import android.content.Context
import java.io.InputStream
import net.cactii.target.R
import net.cactii.target.game.WordFiles

/** Reads the word files bundled in res/raw. */
class AndroidWordFiles(context: Context) : WordFiles {
    private val resources = context.applicationContext.resources

    override fun open(name: String): InputStream =
        resources.openRawResource(IDS[name] ?: error("Unknown word file $name"))

    private companion object {
        // Listed explicitly (not looked up by name) so resource shrinking keeps them.
        val IDS = mapOf(
        "daily_v1" to R.raw.daily_v1,
        "bonus_common" to R.raw.bonus_common,
        "bonus_uk" to R.raw.bonus_uk,
        "bonus_us" to R.raw.bonus_us,
        "nineletterwords_common" to R.raw.nineletterwords_common,
        "nineletterwords_uk" to R.raw.nineletterwords_uk,
        "nineletterwords_us" to R.raw.nineletterwords_us,
        "words_uk" to R.raw.words_uk,
        "words_us" to R.raw.words_us,
        "words_common_a" to R.raw.words_common_a,
        "words_common_b" to R.raw.words_common_b,
        "words_common_c" to R.raw.words_common_c,
        "words_common_d" to R.raw.words_common_d,
        "words_common_e" to R.raw.words_common_e,
        "words_common_f" to R.raw.words_common_f,
        "words_common_g" to R.raw.words_common_g,
        "words_common_h" to R.raw.words_common_h,
        "words_common_i" to R.raw.words_common_i,
        "words_common_j" to R.raw.words_common_j,
        "words_common_k" to R.raw.words_common_k,
        "words_common_l" to R.raw.words_common_l,
        "words_common_m" to R.raw.words_common_m,
        "words_common_n" to R.raw.words_common_n,
        "words_common_o" to R.raw.words_common_o,
        "words_common_p" to R.raw.words_common_p,
        "words_common_q" to R.raw.words_common_q,
        "words_common_r" to R.raw.words_common_r,
        "words_common_s" to R.raw.words_common_s,
        "words_common_t" to R.raw.words_common_t,
        "words_common_u" to R.raw.words_common_u,
        "words_common_v" to R.raw.words_common_v,
        "words_common_w" to R.raw.words_common_w,
        "words_common_x" to R.raw.words_common_x,
        "words_common_y" to R.raw.words_common_y,
        "words_common_z" to R.raw.words_common_z,
        )
    }
}
