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
| `bonus_common`, `bonus_uk`, `bonus_us` | Bonus words (see below): rarer words, accepted but not counted. Same split by spelling, not by letter |
| `nineletterwords_common`, `_uk`, `_us` | Nine-letter puzzle words: 18-byte records of the word (9 ASCII bytes) and, for each letter, how many answers there are with that letter in the centre (unsigned byte, capped at 255) |

The counts include counted answers only (no bonus words), and are exactly what the app's `Dictionary.answersFor` finds (a unit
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
- **Spelling:** American is ESDB spelling `A`. British is spelling `B`, the
  -ise spelling (REALISE, ORGANISE, COLOUR), not `Z`, the Oxford -ize
  spelling (REALIZE, ORGANIZE). Both use rows with no spelling difference
  (`_`). Words that are always spelt with z (SIZE, PRIZE, SEIZE, CAPSIZE,
  MAIZE) have no -ise alternative in the data, so they're `_` and valid
  everywhere. The one non -ize word ESDB lists for `Z` but not `B` is ONWARD
  (British prefers ONWARDS for the adverb), so `Z` rows are also allowed when
  the word has no "iz"/"yz" in it. Dropping `Z` removed 535 -ize words from
  British. Variants up to level 4 ("common variant") are accepted; rarer
  variants, archaic and wrong spellings aren't.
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
  out, apart from those in `allow-usage.txt` (the ARSE family: ARSED,
  ARSING, ARSEHOLE). Words in `exclude.txt` are also left out: slurs and
  crude slang that ESDB doesn't tag. Words with an ordinary meaning (cock,
  prick, dyke, bitch) stay.

### Bonus words

Answers are split by commonness. Words of size ≤ 60 (the default
spell-checker list) are **counted**: they make up the goals, the word count
and the missed-words list. Words of size 61–70 are **bonus words**: accepted
and shown separately, but never counted, so players aren't marked down for
missing words like HAECCEITY, SPHYGMIC or TRUNNION. With the pinned source:
42,695 shared counted answers and 17,893 shared bonus words, 139 of them from
`extra.txt` (British adds 850
and 465, American 863 and 552). The calibration table below predates this
split and counts both.

The app also treats any word it accepts that isn't in a newspaper puzzle's
own list as a bonus word there.

### Plurals

The game's rule is no plurals ending in s. ESDB marks every form, so the rule
can follow the part of speech instead of the spelling. A word ending in s is
left out when it is **most commonly a noun plural** (ESDB forms `ns`/`nss`):
its smallest size as a plural is smaller than its smallest size as any other
reading (base noun, verb form, adjective and so on). Only main-spelling
readings (variant level 0–1) that aren't marked uncommon, infrequent or
archaic count. A tie keeps the word.

- **Left out:** THORNS, THRONES, CATS (the verb "cats" is marked uncommon),
  TOWNS. BUSES is left out in British, where the verb form is a spelling
  variant (BUSSES), but kept in American, where "buses" is the normal verb
  form.
- **-s verb forms are kept:** RUNS, THROWS, GOES, WALKS. Most of these are
  combined noun/verb entries in ESDB (form `ms`), which it only creates when
  the verb has a full set of forms. The data can't say whether the noun or
  the verb is more common, so these count as genuine verb forms and are
  kept. The same applies to MEANS, GLASSES, BATS and BOOKS.
- **Kept, because the base form is at least as common:** NEWS, LENS, GLASS,
  THUS, BASIS, SPECIES, SERIES, PANTS, SCISSORS, MEASLES, ALMS, OATS.

`include.txt` lists words that are a noun or adjective in their own right
but which the data says are mostly used as plurals. They skip the plural
rule but still pass every other filter:

| Word | Why |
|---|---|
| BLUES | Music genre, and feeling down |
| DOMINOES | The game |
| MANNERS | Etiquette ("good manners") |
| CUSTOMS | The border authority |
| DIVERS | Adjective, "various" ("divers reasons") |
| STARKERS | Adjective, informal "naked" |

These came from reviewing the 56 -s words the rule drops despite having a
base reading of their own, and the SMH misses. Fields of study such as
FORENSICS and GRAPHICS were left out, as were mainly plural uses (HOURS,
LYRICS).

Plurals that don't end in s (GEESE, CHILDREN, DATA) are allowed, as before.

### Extra words

`extra.txt` lists hand-picked words from beyond the size limit, accepted as
bonus words in both spellings. Size 80 adds about 19,300 words (British), and
most are obscure (CRUMBUM, LIEFLY, YEUKS), but a few are words players expect,
such as ASHED and ASHES ("ashes a cigarette"), which a player reported as
rejected. ASHES is here rather than in `include.txt` because only its rare
verb sense justifies it; as a counted word it would change puzzle goals. The list was chosen on
2026-11-28 from two passes:

- Size-80 forms of a common word (base size 40 or less), e.g. ASHED from ASH,
  PRANKED, UPSCALING, CURIOUSER: 1,197 candidates, reviewed by hand.
- The size-80 words seen most often in everyday text (Zipf frequency 2.0 or
  more in the `wordfreq` package, used only to rank them for review): 1,080
  candidates, mostly names, misspellings and specialist terms. Kept: food and
  drink (PARMESAN, MERLOT), Australian and British words (BUSHFIRE, LANEWAY,
  BLIGHTY) and modern terms (EUROZONE, TRACKPAD).

Left out: trade names (VELCRO, BIRO), words usually capitalised (SIAMESE),
halves of phrases (NOUVEAU), vulgar slang, and specialist terms. Words in
`exclude.txt` stay excluded.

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
| ESDB size ≤ 60, all -s forms dropped¹ | 38,577 | 81.2% | 2.9 | |
| ESDB size ≤ 70, all -s forms dropped | 55,788 | 95.6% | 6.7 | 8 / 45 |
| ESDB size ≤ 80, all -s forms dropped | 74,307 | 97.3% | 13.1 | |
| **ESDB size ≤ 70, current rules** | 61,792 | **95.7%** | **13.4** | 9 / 45 |

¹ Measured with an earlier version of the other filters.

SMH never accepts -s verb forms, so most extras under the current rules are
words like ABATES, AIMS and BEGS. The rest are less common words SMH leaves
out (ABRI, BOING, FOETID, SCARILY). Most remaining misses are rare words SMH
takes from a larger dictionary (CERE, DHOL, FETOR, PATU, WETA). The old
lists' extras were mostly plurals (ARROWS, CHEFS), which the old game
accepted despite its own rules.

## Licence

ESDB is © Kevin Atkinson, under an MIT-like licence that requires its notice
in all copies and in supporting documentation. The notice is in
[`COPYRIGHT-ESDB.txt`](COPYRIGHT-ESDB.txt) and in the app's Help dialog
("Word list"). Only the base ESDB notice applies, because the build uses no
Australian (`D`/`AU`) data and nothing above size 80 (UKACD).

## Daily puzzle pool

`build_daily_pool.py` writes the frozen word pool for the built-in daily
puzzle (`daily_v1` in `res/raw`), one `WORD:centreIndex` per line. It reads
the committed word lists above, not ESDB. Each word is a shared
British/American nine-letter word whose centre letter gives 20 to 40 counted
answers in both spellings: 5,880 words, about 16 years of puzzles.

The app shuffles the pool with a fixed seed (`game/DailyPuzzles.kt`), so
**the pool must never change once released**. The script refuses to
overwrite one. When the word lists change, run

    tools/wordlist/build_daily_pool.py --version 1 --check

to see how many entries have drifted outside 20 to 40. A few are harmless:
answers always come from the player's installed word list. If many drift,
write `--version 2` and have it take over from a later puzzle number.
