# Fonts

The app bundles three Google Fonts families so text renders in the design's type on first launch,
with no download and no font swap:

| File in `app/src/main/res/font` | Family | Weight |
|---|---|---|
| `newsreader_medium.ttf` | Newsreader | 500, optical size 24 |
| `newsreader_italic.ttf` | Newsreader Italic | 400, optical size 16 |
| `inter_regular.ttf`, `inter_medium.ttf`, `inter_semibold.ttf` | Inter | 400, 500, 600, optical size 14 |
| `jetbrains_mono_medium.ttf` | JetBrains Mono | 500 |

Each is a static instance of the variable font in github.com/google/fonts, cut to Latin,
Latin Extended and common punctuation with fontTools to keep the APK small. All three families are
under the SIL Open Font License 1.1; the license texts are in this folder.
