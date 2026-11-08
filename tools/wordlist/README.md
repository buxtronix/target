# Word list generator

`build_wordlist.py` builds the game's word lists in `app/src/main/res/raw/`
from the [English Speller Database](https://github.com/en-wl/wordlist)
(ESDB, formerly SCOWL). It replaces the 12dicts-based lists the game used
since 2009.

## Running it

Python 3.7+ and git; standard library only.

    # Clone the pinned ESDB commit into a scratch directory and build:
    tools/wordlist/build_wordlist.py --clone /tmp/en-wl

    # Or use an existing checkout (it must be at the pinned commit):
    tools/wordlist/build_wordlist.py --wordlist ~/src/wordlist

The first run builds ESDB's `scowl.db` (about 90 seconds); after that a build
takes a few seconds. The output is deterministic, so running it again at the
same commit changes nothing. Afterwards run `./gradlew testDebugUnitTest`.

**Pinned source:** en-wl/wordlist commit
`1e5b7d3a72f47a71da5d28686c1dd4b397178485` (24 June 2026). To update, check out
a newer commit, run with `--allow-other-commit`, review the changes, and update
`PINNED_COMMIT` in the script.

## Output

The formats are unchanged from the original game (see `game/Dictionary.kt`):

| File | Contents |
|---|---|
| `words_common_a` … `words_common_z` | Answers valid in both British and American spelling, by first letter, one UPPERCASE word per line, sorted |
| `words_uk`, `words_us` | Answers valid in only one of them |
| `nineletterwords_common`, `_uk`, `_us` | Nine-letter puzzle words: 18-byte records of the word (9 ASCII bytes) and, for each letter, how many answers there are with that letter in the centre (unsigned byte, capped at 255) |

The counts are exactly what the app's `Dictionary.answersFor` finds (a unit
test checks a sample). For shared nine-letter words they're counted with
British spelling; the counts only steer the choice of difficulty, and the game
always works out the real answers when a puzzle starts.

## What counts as an answer

Each ESDB row is a word form with a size (commonness), spelling code, variant
level, part of speech and optional tags. A word is an answer when it has at
least one row passing all of these:

- **Shape:** lowercase letters a–z only, 4–9 letters. This removes proper
  nouns and other capitalised words, hyphenated and open compounds,
  apostrophes and digits, as the game's rules require. Accents are removed
  first (café → CAFE, épée → EPEE), since these are ordinary English words;
  SMH accepts them in this form too.
- **Commonness:** size ≤ 70, ESDB's "large" dictionary of words in most
  dictionaries. Size 80 adds "strange and unusual words people like to use in
  word games"; measured against SMH (below) it doubles the number of obscure
  extra words for little gain. Sizes above 80 would also bring in the UKACD
  data, which has its own copyright terms.
- **Spelling:** British is ESDB spellings `B` (-ise) and `Z` (-ize, Oxford)
  plus words with no spelling difference, so both *realise* and *realize* are
  accepted, as in most British dictionaries. American is spelling `A`.
  Variants up to level 4 ("common variant") are accepted; rarer variants,
  archaic and wrong spellings aren't.
- **Region:** British accepts untagged and `GB`-tagged words; American
  accepts untagged and `US`-tagged. Canadian (`C`/`CA`) and Australian
  (`D`/`AU`) data aren't used. Australian spelling matches British for this
  game, `AU`-tagged words made no measurable difference against SMH's
  Australian puzzles, and using them would add a second copyright notice.
- **Not a real word on its own:** abbreviations, prefixes and suffixes,
  multi-word parts, contractions and non-words (roman numerals) are left out,
  as are rows classed as abbreviations.
- **Categories and usage:** only uncategorised words (no programmer slang or
  roman numerals). Words tagged offensive, vulgar or nonstandard are left
  out, and so are the words in `exclude.txt`: slurs and crude slang that ESDB
  doesn't tag. Words with an ordinary meaning (cock, prick, dyke, bitch) stay.

### Plurals and other -s words

The game's rule is no plurals ending in s. ESDB marks every form, so the rule
can be applied properly instead of by spelling. A word ending in s is left out
when it is **most commonly** an -s inflection: a noun plural (`ns`), a
noun/verb -s form (`ms`) or a third-person verb (`vs`). In practice its
smallest size as one of those forms is smaller than its smallest size as
anything else (a base noun, verb, adjective, adverb and so on).

- Left out: THORNS, CATS, BUSES, GLASSES, and also RUNS, THROWS and GOES.
  They're plurals as well as verb forms, and SMH's Target Time never accepts
  -s verb forms either.
- Left out because the plural is the common sense: BATS (plural, size 35;
  "bats" meaning crazy, size 70), AIRS, BEADS, BLUES (SMH does accept BLUES),
  MEANS.
- Kept, because the base form is at least as common: NEWS, LENS, GLASS, BUS,
  THUS, BASIS, SPECIES, SERIES, PANTS, SCISSORS, MEASLES, ALMS, OATS.

Plurals that don't end in s (GEESE, CHILDREN, DATA) are allowed, as before.

### Nine-letter puzzle words

These must also be answers in their dialect, and must be more familiar: size
≤ 60 (the default spell-check size) and the preferred spelling (variant level
≤ 1). All nine-letter words in the SMH sample below are size 60 or less.
Rarer nine-letter words are still accepted as answers, for example when they
are anagrams of the puzzle word.

## Calibration against SMH Target Time

45 SMH puzzles (every other day from 12 August to 8 November 2026, 1,600
answers) were compared with what each list accepts on the same grids, using
British spelling:

| | Words | SMH answers accepted | Extra words per puzzle | Puzzles with every SMH answer |
|---|---|---|---|---|
| Old 12dicts lists | 25,174 | 81.2% | 10.3 | 0 / 45 |
| ESDB, size ≤ 60 | 38,577 | 81.2% | 2.9 | |
| **ESDB, size ≤ 70 (chosen)** | 55,788 | **95.6%** | **6.7** | 8 / 45 |
| ESDB, size ≤ 80 | 74,307 | 97.3% | 13.1 | |
| ESDB, size ≤ 70, no plural filter¹ | 77,659 | 94.4% | 24.0 | |

¹ Measured with variants limited to level 1 and an earlier version of the
other filters.

Most of the old list's "extra" words were plurals and -s verbs (ABATES,
ARROWS, CHEFS), which the old game accepted despite its own rules. Most of
the remaining misses are rare words SMH takes from a larger dictionary (CERE,
DHOL, FETOR, PATU, WETA). Most remaining extras are less common words SMH
leaves out (ABRI, BELTER, DEFTER, SWOT, TWEE).

## Licence

ESDB is © Kevin Atkinson, under an MIT-like licence that requires its notice
in all copies and in supporting documentation. The notice is in
[`COPYRIGHT-ESDB.txt`](COPYRIGHT-ESDB.txt) and in the app's Help dialog
("Word list"). Only the base ESDB notice applies, because the build uses no
Australian (`D`/`AU`) data and nothing above size 80 (UKACD).
