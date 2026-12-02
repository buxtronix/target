# Notes for Claude

Target is an Android word game (Kotlin, Jetpack Compose, Material 3).
See `PROGRESS.md` for status and `PROPOSALS.md` for designs not yet built.
`MARKET_RESEARCH.md` (competing apps and sites, 2026-11-15) is a private local
file: it's in `.gitignore` and must never be committed or quoted in the repo.

## Building and testing

- Use Android Studio's JDK: `export JAVA_HOME=/opt/android-studio/jbr`.
  The system JDK (11) is too old.
- `./gradlew testDebugUnitTest assembleDebug lintDebug`. Keep lint at zero errors.
- compileSdk is 37 (navigation-compose requires it); targetSdk stays 36.
- The game rules, dictionary, save format and SMH parser live in `game/` with
  no Android dependencies. Put new logic there and unit-test it on the JVM.
- A Kotlin `repeat { return@repeat }` only skips an iteration; use a `for`
  loop with `break` to stop early.
- In Compose, `fillMaxWidth()` before `aspectRatio(1f)` stops a square from
  shrinking to fit the height; size the grid explicitly instead.
- Text drawn outside a Material surface defaults to black; anything over the
  paper background must get its colour from the theme (`PaperBackground`
  provides `LocalContentColor`).
- A screen recreated by navigation re-runs `LaunchedEffect`s for state that
  is still in the ViewModel. Guard one-shot animations (see `lastAnimated` in
  `PlayLayout.kt`).

## Compatibility rules

- Keep the package name, SharedPreferences keys and the 1.x save-file format
  readable. New save data goes in the optional `@@META@@` section; random
  games must still save byte-for-byte in the 1.x format.
- Preference values once shipped keep their meaning (e.g. theme "light"
  means Newspaper).
- Regenerate word lists only with `tools/wordlist/build_wordlist.py` and keep
  `DictionaryTest` passing.
- Never edit the daily pools (`res/raw/daily_v*`) or anything in
  `game/DailyPuzzles.kt` that affects which puzzle a day gets; the pinned
  test in `DailyPuzzlesTest` guards this. Changes go in a new pool version.

## Working on the user's phones

The test devices, their unlock rules and other details are in
`CLAUDE.local.md`, which is git-ignored: never put serials, PINs, addresses
or device names in tracked files. `PROGRESS.md` and `PROPOSALS.md` are
local-only notes too (also git-ignored).

- **Always back up the app's data before installing or testing on a device**,
  and restore it byte-for-byte afterwards: `files/savedgame*` (the current
  game, `savedgame.home` and locked games), `files/recent/*` (kept random
  games), `files/stats` (stats and streak records), `files/trophies`
  (trophy tiers awarded and seen), `files/daily/*`,
  `files/target_daily/*` and
  `shared_prefs/net.cactii.target_preferences.xml`, via
  `adb exec-out run-as net.cactii.target cat ...`. The phones hold the user's
  real games. Overwriting them by accident has happened twice.
- `run-as` only works on debug builds. If a release build is installed, the
  backup can only be taken after installing a debug build over it
  (same debug signing key, so `install -r` keeps the data).
- Use the SDK's adb (`~/Android/Sdk/platform-tools/adb`, put it first in
  `PATH`). `/usr/bin/adb` is older: mixing the two restarts the adb server
  mid-test and drops wireless connections.
- Install with `adb install -r --user 0`: commands without `--user 0` fail on
  phones with a work profile.
- Check `dumpsys window | grep isKeyguardShowing` before UI work, and follow
  `CLAUDE.local.md` on locked devices.
- Screens move as the layout changes: find tap targets from a uiautomator
  dump, not from fixed coordinates.
- To check animations, record with `adb shell screenrecord` and pull frames
  with ffmpeg; screenshots are too slow.
- Return a phone to the app the user had open when done.
- Check which app is in front before installing, on every attached phone; if
  Target is open, stop and ask first, because an install restarts it. Make
  the check abort the script, not just print. Match `ResumedActivity` in
  `dumpsys activity activities`: `topResumedActivity` is missing while the
  screen is off, and an empty result must stop the script, not pass it.
- Compare the data with the last backup before reusing it; if anything
  differs (e.g. the user changed the theme), take a fresh backup and keep
  their change.

## Sharing builds

- The artifact host won't serve .zip or .apk files, and `downloads.save`
  doesn't accept .apk. What worked: zip the APK, publish it as base64 text
  (`build.b64.txt`), and have the page rebuild the bytes and call
  `downloads.save` with a `.zip` name.
- The debug APK (about 20 MB) is too large for an artifact; use the release
  build (about 1.7 MB) signed with `~/.android/debug.keystore` via `apksigner`.
