#!/usr/bin/env python3
"""Builds the frozen pools of nine-letter words for Target's built-in daily puzzles.

Writes app/src/main/res/raw/daily_v<N>_easy, _medium and _hard. Each line is
WORD:centreIndex, sorted. The app shuffles each pool with a fixed seed and
takes one entry per day, so these files must never change once shipped: a
later pool is a new version (v2...) that takes over from a set day (see
game/DailyPuzzles.kt). This script refuses to overwrite an existing pool.

The pools are built from the committed word lists (res/raw), which
build_wordlist.py makes, so no ESDB checkout is needed:

  - The nine-letter word must be valid in both British and American spelling
    (nineletterwords_common), so the grid doesn't depend on the spelling
    setting. The answers come from the player's own spelling at play time.
  - An entry's centre letter must give a word count in its band with both
    British and American answers. Words with no such letter are left out.
  - Each word is in only one pool, so a day's three puzzles are always
    different words. A word that fits several bands goes in whichever
    of them has the fewest words so far, which balances the pools; a hash of the word picks its centre letter, so the output is
    deterministic.

Usage:
    tools/wordlist/build_daily_pool.py --version 1          # write the v1 pools
    tools/wordlist/build_daily_pool.py --version 1 --check  # check existing pools against today's lists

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

# Must match DailyBand in game/DailyPuzzles.kt. Disjoint, unlike the random
# game's word counts, so every entry belongs to exactly one band. Easy starts
# at 10 so a shared daily puzzle is never a three-word one.
BANDS = {
    "easy": range(10, 31),
    "medium": range(31, 76),
    "hard": range(76, 251),
}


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


def band_of(count):
    for name, r in BANDS.items():
        if count in r:
            return name
    return None


def stable_pick(options, salt):
    """Picks from options by a hash, so the result doesn't depend on Python's hash seed."""
    h = int.from_bytes(hashlib.sha256(salt.encode("ascii")).digest()[:8], "big")
    return options[h % len(options)]


def build():
    idx = {d: index(words) for d, words in lexicons().items()}
    pools = {name: [] for name in BANDS}
    for word in read_nine("nineletterwords_common"):
        uk = centre_counts(word, idx["uk"])
        us = centre_counts(word, idx["us"])
        # Centre letters (first index of each distinct letter) and the band they fit under both spellings.
        fits = collections.defaultdict(list)
        for i, c in enumerate(word):
            if word.index(c) != i:
                continue
            band = band_of(uk[i])
            if band is not None and band == band_of(us[i]):
                fits[band].append(i)
        if not fits:
            continue
        band = min(sorted(fits), key=lambda b: len(pools[b]))
        centre = stable_pick(fits[band], "centre:" + word)
        pools[band].append(f"{word}:{centre}")
    return {name: sorted(entries) for name, entries in pools.items()}


def path_for(version, band):
    return os.path.join(RAW, f"daily_v{version}_{band}")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--version", type=int, required=True, help="pool version to write or check")
    parser.add_argument("--check", action="store_true",
                        help="check existing pools: every entry's centre letter still fits its band")
    args = parser.parse_args()

    if args.check:
        idx = {d: index(words) for d, words in lexicons().items()}
        drifted = 0
        total = 0
        for band, r in BANDS.items():
            for entry in read_lines(os.path.basename(path_for(args.version, band))):
                word, centre = entry.split(":")
                centre = int(centre)
                total += 1
                counts = {d: centre_counts(word, idx[d])[centre] for d in idx}
                if not all(n in r for n in counts.values()):
                    drifted += 1
                    log(f"{band}: {word} centre {word[centre]} now gives {counts}")
        log(f"{total} entries, {drifted} outside their band with the current word lists")
        return

    existing = [p for p in (path_for(args.version, b) for b in BANDS) if os.path.exists(p)]
    if existing:
        sys.exit(f"Refusing to overwrite frozen pools: {', '.join(existing)}. Make a new --version instead.")
    pools = build()
    for band, entries in pools.items():
        with open(path_for(args.version, band), "w", encoding="ascii", newline="\n") as f:
            for e in entries:
                f.write(e + "\n")
        log(f"{band}: {len(entries)} words (~{len(entries) / 365:.1f} years)")


if __name__ == "__main__":
    main()
