# Learn Chinese

A Kahoot-style quiz Android app for recognising simplified Chinese characters.

- **Top half:** the character's stroke-order animation (an SVG).
- **Bottom half:** four coloured answer tiles (▲ ◆ ● ■), each with a pinyin reading and its tone mark. Pick the right one before the timer runs out.
- Points depend on speed (1000 down to 500 over 20 s), with a streak bonus of +100 per correct answer in a row, up to +500. Missed characters are listed at the end so you can review them. Each mode and question count keeps an arcade-style top-10 table: make the list and you enter three initials (▲ / ▼ to pick each letter).
- After you answer, the phone says the character aloud using Chinese text-to-speech (if a zh-CN voice is installed). The 🔊 button replays it, and ↻ replays the stroke animation.
- **Answer modes:** *Mixed* (default) shows the correct pinyin, a tone trap (same letters, wrong tone) and two sound-alike syllables, e.g. for 我 `wǒ`: `wò`, `wǔ`, `yǒ`. Sound-alikes are always real Mandarin syllables: one letter changed, added or removed, or a commonly confused initial swapped (zh↔j, n↔l, …). *Tones only* shows the same syllable in four tones. The answer lands on a random tile every question.
- Works on Android 10 (API 29) through Android 17 (targetSdk 37). Built without Android Studio or Gradle, the same way as `apk-brightness` and `apk-volume`.

## Adding characters

Edit `assets/chars.tsv`. Each line has three TAB-separated fields:

```
妈	mā	mother
你好	nǐ hǎo	hello        # separate the syllables of a word with spaces
```

## Stroke animations

Put SVGs in `assets/svg/`. Each character's file can be named in any of these ways:

| Name | Example for 妈 |
|---|---|
| the character | `妈.svg` |
| decimal code point | `22920.svg` |
| hex code point | `5988.svg`, `u5988.svg` |

The SVG is inlined into a WebView page and scaled to fill the top half, so any CSS, SMIL or script animation inside it plays as written. A character without an SVG falls back to a large plain glyph with a simple reveal. The home screen shows how many characters have an SVG.

## Building

Uses the same toolchain as the sibling apps (`default-jdk-headless aapt dalvik-exchange zipalign apksigner android-sdk-platform-23`, plus the API 29 `android.jar`). See `../apk-volume/README.md` for the one-time setup.

```bash
./build.sh                                    # → LearnChinese.apk
KEYSTORE=/path/to/debug.keystore ./build.sh
cp LearnChinese.apk /sdcard/Download/         # then install it from a file manager
```

Bump `versionCode` in `AndroidManifest.xml` each time you install over an existing build.

## Project layout

```
AndroidManifest.xml        package learnchinese.app, portrait, TTS <queries>, minSdk 29 / targetSdk 37
assets/chars.tsv           the deck
assets/svg/                stroke-animation SVGs
src/learnchinese/app/
  MainActivity.java        home, question and results screens (UI built in code), timer, scoring, TTS
  Deck.java                loads chars.tsv
  Pinyin.java              reads and rewrites tone marks (used to make the tone-trap answers)
  Svg.java                 finds a character's SVG and builds the WebView page
res/                       app name + launcher icon
tools/make_icon.py         regenerates the icons
build.sh                   build script
```

## Development notes

- Compiled against API 29: only call APIs that exist in API 29. No lambdas (dx rejects `invokedynamic`), so use anonymous classes. Java only, no AndroidX.
- targetSdk 35+ is edge-to-edge, so each screen's root uses `setFitsSystemWindows(true)`.
- Speaking the character is disabled until you answer, because hearing it would give the answer away.
