Target - a game for Android
===========================

This is the classic anagram word puzzle as printed in daily newspapers
worldwide, now recreated for the Android mobile platform.

The game is [available on Google Play.](https://play.google.com/store/apps/details?id=net.cactii.target)

How is it played?
-----------------

From a grid of nine letters, how many words of four letters or more can you find? Each
word must contain the middle letter, and there must be at least one nine-letter
word. No plurals ending in 'S', no hyphenated words, no foreign words and no words
with initial capital.

Screenshots
-----------
![The game in the Newspaper theme, the home screen, and the game in the Dark theme](screen.png)

Building
--------

Target is written in Kotlin with Jetpack Compose. You need JDK 17 or newer
(Android Studio's bundled JDK works) and the Android SDK.

    ./gradlew assembleDebug      # build app/build/outputs/apk/debug/app-debug.apk
    ./gradlew testDebugUnitTest  # run the unit tests

The game rules, dictionary and save format live in
`app/src/main/kotlin/net/cactii/target/game/` and have no Android
dependencies, so the unit tests run on the JVM against the real word lists.

The word lists in `app/src/main/res/raw/` are generated from the English
Speller Database by `tools/wordlist/build_wordlist.py`; see
[`tools/wordlist/README.md`](tools/wordlist/README.md) for how they're built
and the rules they follow.

Licence/Copyright
-----------------

Licenced under the GPL v3.

Copyright 2009-2018 Ben Buxton.

