#!/usr/bin/env python3
"""Builds Target's word lists from the English Speller Database (en-wl/wordlist).

Writes these files into app/src/main/res/raw/ (see tools/wordlist/README.md):

    words_common_a .. words_common_z   answers valid in British and American spelling
    words_uk, words_us                 answers valid in only one of them
    bonus_common, bonus_uk, bonus_us   rarer words (and extra.txt), accepted as bonus words but not counted
    nineletterwords_common/_uk/_us     the nine-letter words puzzles are built from

Usage:
    tools/wordlist/build_wordlist.py --clone /tmp/en-wl     # clone the pinned commit and build
    tools/wordlist/build_wordlist.py --wordlist ~/src/wordlist

Standard library only. The output is deterministic for a given source commit.
"""

import argparse
import collections
import itertools
import os
import re
import sqlite3
import subprocess
import sys
import unicodedata

# The en-wl/wordlist commit the committed lists were built from.
PINNED_COMMIT = "1e5b7d3a72f47a71da5d28686c1dd4b397178485"
REPO_URL = "https://github.com/en-wl/wordlist.git"

# ---- Selection rules (see README.md for the reasoning) ----

MIN_LENGTH, MAX_LENGTH = 4, 9

# ESDB "size": 35 small ... 60 default speller ... 70 large ... 80 word-game words.
# Words up to ANSWER_MAX_SIZE are accepted. Those above COUNTED_MAX_SIZE are
# bonus words: accepted, but not counted towards the goals or word counts.
ANSWER_MAX_SIZE = 70
COUNTED_MAX_SIZE = 60
# Variant levels: 0 normal, 1-3 equal/preferred alternatives, 4 common variant.
ANSWER_MAX_VARIANT = 4

# Nine-letter words a puzzle is built around must be more familiar.
NINE_MAX_SIZE = 60
NINE_MAX_VARIANT = 1

# Spelling codes and region tags for each dialect. British is ESDB's "B"
# (-ise) spelling; Oxford "Z" (-ize) rows are only used for words that aren't
# -ize/-yze spellings (in practice just ONWARD, which ESDB lists for "Z" but
# not "B"). Words like SIZE and PRIZE have no -ise alternative, so they're
# spelling "_" and valid everywhere. Canadian ("C"/"CA") and Australian
# ("D"/"AU") data aren't used: British covers Australian spelling for the
# game, and the AU data carries an extra copyright notice.
DIALECTS = {
    "uk": {"spellings": {"_", "B"}, "oxford_non_ize": True, "regions": {"", "GB"}},
    "us": {"spellings": {"_", "A"}, "oxford_non_ize": False, "regions": {"", "US"}},
}
IZE_RE = re.compile(r"[iy]z")

# Parts of speech that aren't standalone words.
NON_WORD_POS = {"abbr", "x", "pre", "suf", "wp", "we", "s"}
# Noun plural forms. "ms" (the -s form of a combined noun/verb entry, e.g.
# RUNS) is deliberately not here: ESDB only combines a noun and verb when the
# verb is genuine, so those words count as verb forms and are kept.
NOUN_PLURALS = {"ns", "nss"}
EXCLUDED_POS_CLASSES = {"abbr", "abbr?"}
EXCLUDED_USAGE = {"offensive-1", "offensive-2", "vulgar-1", "vulgar-3", "nonstandard"}
# Only uncategorised words: no "hacker" slang, roman numerals and so on.
ALLOWED_CATEGORIES = {""}
# Entry ranks: "@" marks an archaic form (HATH, DOTH, SHALT) and "!" a form
# that is "nearly non-existent" (AXEMEN); rows with either are ignored.
# "-" marks a "significantly less common form" (LITTLER, MOMENTA): such rows
# can make a word a bonus word, never a counted one.
IGNORED_RANKS = {"@", "!"}
UNCOMMON_RANK = "-"

WORD_RE = re.compile(r"^[a-z]+$")
HERE = os.path.dirname(os.path.abspath(__file__))
REPO_ROOT = os.path.abspath(os.path.join(HERE, "..", ".."))
DEFAULT_OUT = os.path.join(REPO_ROOT, "app", "src", "main", "res", "raw")


def log(msg):
    print(msg, file=sys.stderr)


def deaccent(word):
    """café -> cafe. Accented loanwords are common English words without their marks."""
    return "".join(c for c in unicodedata.normalize("NFKD", word) if not unicodedata.combining(c))


def prepare_source(args):
    path = args.wordlist or args.clone
    if args.clone and not os.path.isdir(os.path.join(path, ".git")):
        log(f"Cloning {REPO_URL} into {path}")
        subprocess.run(["git", "clone", "-q", REPO_URL, path], check=True)
        subprocess.run(["git", "-C", path, "checkout", "-q", PINNED_COMMIT], check=True)
    head = subprocess.run(["git", "-C", path, "rev-parse", "HEAD"], capture_output=True, text=True).stdout.strip()
    if head != PINNED_COMMIT:
        msg = f"{path} is at {head or 'unknown'}, not the pinned commit {PINNED_COMMIT}"
        if not args.allow_other_commit:
            sys.exit(msg + " (use --allow-other-commit to build from it anyway, then update PINNED_COMMIT)")
        log("Warning: " + msg)
    db = os.path.join(path, "scowl.db")
    if not os.path.exists(db):
        log("Building scowl.db (takes a minute or two)")
        subprocess.run([sys.executable, "combine.py", "create-db", "scowl.db"], cwd=path, check=True,
                       stdout=subprocess.DEVNULL)
    return db, head


def load_rows(db, usage_allowed):
    con = sqlite3.connect(db)
    query = """select word, size, spelling, variant_level, pos, coalesce(pos_class, ''),
                      coalesce(category, ''), coalesce(region, ''), coalesce(usage_note, ''),
                      coalesce(entry_rank, '')
               from scowl_"""
    rows = []
    for word, size, spelling, level, pos, pos_class, category, region, usage, rank in con.execute(query):
        word = deaccent(word)
        if not (MIN_LENGTH <= len(word) <= MAX_LENGTH and WORD_RE.match(word)):
            continue  # capitalised, hyphenated, apostrophes, spaces, digits, wrong length
        if pos in NON_WORD_POS or pos_class in EXCLUDED_POS_CLASSES:
            continue
        if category not in ALLOWED_CATEGORIES:
            continue
        if usage in EXCLUDED_USAGE and word not in usage_allowed:
            continue
        rows.append((word, size, spelling, level, pos, region, rank))
    con.close()
    return rows


def read_word_file(name):
    with open(os.path.join(HERE, name), encoding="utf-8") as f:
        return {line.strip() for line in f if line.strip() and not line.startswith("#")}


def select(rows, dialect, max_size, max_variant, excluded, included, skip_uncommon=False):
    """Words for one dialect.

    A word ending in s is left out when it is most commonly a noun plural: its
    smallest size as a plural is below its smallest size as any other reading
    (base form, verb form, adjective...). Other readings only count when they
    are the main spelling (variant level 0-1) and not marked uncommon,
    infrequent or archaic. Ties keep the word. Words in include.txt skip this
    rule, but still have to pass every other filter.

    Rows ranked archaic or nearly non-existent are ignored, as are rows ranked
    uncommon when skip_uncommon is set.
    """
    spellings, regions = dialect["spellings"], dialect["regions"]
    plural = collections.defaultdict(lambda: 999)
    other = collections.defaultdict(lambda: 999)
    seen = set()
    for word, size, spelling, level, pos, region, rank in rows:
        if size > max_size or level > max_variant or region not in regions:
            continue
        if rank in IGNORED_RANKS or (skip_uncommon and rank == UNCOMMON_RANK):
            continue
        if spelling not in spellings and not (
            dialect["oxford_non_ize"] and spelling == "Z" and not IZE_RE.search(word)
        ):
            continue
        seen.add(word)
        if pos in NOUN_PLURALS:
            plural[word] = min(plural[word], size)
        elif level <= 1 and rank == "":
            other[word] = min(other[word], size)
    words = set()
    for word in seen:
        if word in excluded:
            continue
        if word.endswith("s") and word not in included and plural[word] < other[word]:
            continue
        words.add(word)
    return words


def subset_signatures(word):
    """Sorted-letter signatures of every sub-multiset of word's letters, 4 letters or more."""
    sigs = set()
    for n in range(MIN_LENGTH, len(word) + 1):
        for combo in itertools.combinations(sorted(word), n):
            sigs.add("".join(combo))
    return sigs


def centre_counts(word, by_signature):
    """For each letter of word, how many answers there are with it as the centre
    letter: exactly what the app's Dictionary.answersFor would find."""
    found = set()
    for sig in subset_signatures(word):
        found.update(by_signature.get(sig, ()))
    found.discard(word)
    return [min(255, sum(1 for w in found if c in w)) for c in word]


def index(words):
    by_signature = collections.defaultdict(list)
    for w in words:
        by_signature["".join(sorted(w))].append(w)
    return by_signature


def write_list(path, words):
    with open(path, "w", encoding="ascii", newline="\n") as f:
        for w in sorted(words):
            f.write(w.upper() + "\n")


def write_nine(path, words, lexicon):
    by_signature = index(lexicon)
    with open(path, "wb") as f:
        for w in sorted(words):
            f.write(w.upper().encode("ascii"))
            f.write(bytes(centre_counts(w, by_signature)))


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    source = parser.add_mutually_exclusive_group(required=True)
    source.add_argument("--wordlist", help="path to an existing en-wl/wordlist checkout")
    source.add_argument("--clone", help="clone the pinned commit into this directory (if not already there)")
    parser.add_argument("--out", default=DEFAULT_OUT, help="output directory (default: the app's res/raw)")
    parser.add_argument("--allow-other-commit", action="store_true", help="build from a checkout at another commit")
    args = parser.parse_args()

    db, head = prepare_source(args)
    excluded = read_word_file("exclude.txt")
    included = read_word_file("include.txt")
    extra = read_word_file("extra.txt")
    bad = sorted(w for w in extra if not (MIN_LENGTH <= len(w) <= MAX_LENGTH and WORD_RE.match(w)))
    if bad:
        sys.exit(f"extra.txt: not 4-9 lowercase letters: {', '.join(bad)}")
    rows = load_rows(db, read_word_file("allow-usage.txt"))
    log(f"Source {head}: {len(rows)} candidate rows")

    accepted = {d: select(rows, cfg, ANSWER_MAX_SIZE, ANSWER_MAX_VARIANT, excluded, included)
                for d, cfg in DIALECTS.items()}
    # Counted answers: the commoner words. The rest of the accepted words are bonus words.
    answers = {d: select(rows, cfg, COUNTED_MAX_SIZE, ANSWER_MAX_VARIANT, excluded, included, skip_uncommon=True)
               & accepted[d] for d, cfg in DIALECTS.items()}
    # Hand-picked words from beyond the size limit are bonus words in both spellings.
    bonus = {d: (accepted[d] - answers[d]) | (extra - excluded - accepted[d]) for d in DIALECTS}
    nine = {d: {w for w in select(rows, cfg, NINE_MAX_SIZE, NINE_MAX_VARIANT, excluded, included) if len(w) == 9}
            for d, cfg in DIALECTS.items()}
    # A puzzle word must also be an answer word in its dialect.
    nine = {d: nine[d] & answers[d] for d in nine}

    common = answers["uk"] & answers["us"]
    uk_only = answers["uk"] - common
    us_only = answers["us"] - common
    bonus_common = bonus["uk"] & bonus["us"]
    nine_common = nine["uk"] & nine["us"]
    nine_uk = nine["uk"] - nine_common
    nine_us = nine["us"] - nine_common

    os.makedirs(args.out, exist_ok=True)
    for letter in "abcdefghijklmnopqrstuvwxyz":
        write_list(os.path.join(args.out, f"words_common_{letter}"), {w for w in common if w[0] == letter})
    write_list(os.path.join(args.out, "words_uk"), uk_only)
    write_list(os.path.join(args.out, "words_us"), us_only)
    write_list(os.path.join(args.out, "bonus_common"), bonus_common)
    write_list(os.path.join(args.out, "bonus_uk"), bonus["uk"] - bonus_common)
    write_list(os.path.join(args.out, "bonus_us"), bonus["us"] - bonus_common)
    # Counts for shared nine-letter words are worked out with British spelling;
    # they only guide difficulty, and the game always computes the real answers.
    write_nine(os.path.join(args.out, "nineletterwords_common"), nine_common, answers["uk"])
    write_nine(os.path.join(args.out, "nineletterwords_uk"), nine_uk, answers["uk"])
    write_nine(os.path.join(args.out, "nineletterwords_us"), nine_us, answers["us"])

    log(f"answers: {len(common)} common, {len(uk_only)} British-only, {len(us_only)} American-only")
    log(f"bonus: {len(bonus_common)} common, {len(bonus['uk'] - bonus_common)} British-only, "
        f"{len(bonus['us'] - bonus_common)} American-only")
    log(f"nine-letter: {len(nine_common)} common, {len(nine_uk)} British-only, {len(nine_us)} American-only")


if __name__ == "__main__":
    main()
