#!/usr/bin/env python3
"""Builds the frozen pool of nine-letter words for Target's built-in daily puzzle.

Writes app/src/main/res/raw/daily_v<N>. Each line is WORD:centreIndex, sorted.
The app shuffles the pool with a fixed seed and takes one entry per day, so
this file must never change once shipped: a later pool is a new version
(v2...) that takes over from a set day (see game/DailyPuzzles.kt). This
script refuses to overwrite an existing pool.

The pool is built from the committed word lists (res/raw), which
build_wordlist.py makes, so no ESDB checkout is needed:

  - The nine-letter word must be valid in both British and American spelling
    (nineletterwords_common), so the grid doesn't depend on the spelling
    setting. The answers come from the player's own spelling at play time.
  - The centre letter must give WORD_COUNT answers (not counting the
    nine-letter word) with both British and American answers. Words with no
    such letter are left out; when several letters fit, a hash of the word
    picks one, so the output is deterministic.

Usage:
    tools/wordlist/build_daily_pool.py --version 1          # write the v1 pool
    tools/wordlist/build_daily_pool.py --version 1 --check  # check an existing pool against today's lists

Standard library only.
"""

import argparse
import collections
import hashlib
import itertools
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
RAW = os.path.abspath(os.path.join(HERE, "..", "..", "app", "src", "main", "res", "raw"))
MIN_LENGTH = 4

# Must match DailyPuzzles.WORD_COUNT in game/DailyPuzzles.kt.
WORD_COUNT = range(20, 41)


def log(msg):
    print(msg, file=sys.stderr)


def read_lines(name):
    with open(os.path.join(RAW, name), encoding="ascii") as f:
        return [line.strip() for line in f if line.strip()]


def read_nine(name):
    with open(os.path.join(RAW, name), "rb") as f:
        data = f.read()
    return [data[i:i + 9].decode("ascii") for i in range(0, len(data), 18)]


def lexicons():
    common = set()
    for letter in "abcdefghijklmnopqrstuvwxyz":
        common.update(read_lines(f"words_common_{letter}"))
    return {
        "uk": common | set(read_lines("words_uk")),
        "us": common | set(read_lines("words_us")),
    }


def index(words):
    by_signature = collections.defaultdict(list)
    for w in words:
        if len(w) >= MIN_LENGTH:
            by_signature["".join(sorted(w))].append(w)
    return by_signature


def centre_counts(word, by_signature):
    """For each letter of word, the number of answers (other than word) with it in the centre."""
    found = set()
    for n in range(MIN_LENGTH, len(word) + 1):
        for combo in set(itertools.combinations(sorted(word), n)):
            found.update(by_signature.get("".join(combo), ()))
    found.discard(word)
    return [sum(1 for w in found if c in w) for c in word]


def stable_pick(options, salt):
    """Picks from options by a hash, so the result doesn't depend on Python's hash seed."""
    h = int.from_bytes(hashlib.sha256(salt.encode("ascii")).digest()[:8], "big")
    return options[h % len(options)]


def build():
    idx = {d: index(words) for d, words in lexicons().items()}
    pool = []
    for word in read_nine("nineletterwords_common"):
        uk = centre_counts(word, idx["uk"])
        us = centre_counts(word, idx["us"])
        # Centre letters (first index of each distinct letter) that fit under both spellings.
        fits = [i for i, c in enumerate(word)
                if word.index(c) == i and uk[i] in WORD_COUNT and us[i] in WORD_COUNT]
        if fits:
            pool.append(f"{word}:{stable_pick(fits, 'centre:' + word)}")
    return sorted(pool)


def path_for(version):
    return os.path.join(RAW, f"daily_v{version}")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--version", type=int, required=True, help="pool version to write or check")
    parser.add_argument("--check", action="store_true",
                        help="check an existing pool: every entry's centre letter still gives 20-40 answers")
    args = parser.parse_args()

    path = path_for(args.version)
    if args.check:
        idx = {d: index(words) for d, words in lexicons().items()}
        entries = read_lines(os.path.basename(path))
        drifted = 0
        for entry in entries:
            word, centre = entry.split(":")
            counts = {d: centre_counts(word, idx[d])[int(centre)] for d in idx}
            if not all(n in WORD_COUNT for n in counts.values()):
                drifted += 1
                log(f"{word} centre {word[int(centre)]} now gives {counts}")
        log(f"{len(entries)} entries, {drifted} outside {WORD_COUNT.start}-{WORD_COUNT.stop - 1} with the current word lists")
        return

    if os.path.exists(path):
        sys.exit(f"Refusing to overwrite the frozen pool {path}. Make a new --version instead.")
    pool = build()
    with open(path, "w", encoding="ascii", newline="\n") as f:
        for e in pool:
            f.write(e + "\n")
    log(f"{len(pool)} words (~{len(pool) / 365:.1f} years)")

if __name__ == "__main__":
    main()
