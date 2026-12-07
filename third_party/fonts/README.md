# Fonts

The app bundles three font families so text renders in the design's type on first launch,
with no download and no font swap:

| File in `app/src/main/res/font` | Family | Weight |
|---|---|---|
| `google_sans_flex_wide_medium.ttf`, `google_sans_flex_wide_semibold.ttf` | Google Sans Flex | 500, 600, width 151 (full wide), optical size 28 |
| `inter_regular.ttf`, `inter_medium.ttf`, `inter_semibold.ttf` | Inter | 400, 500, 600, optical size 14 |
| `jetbrains_mono_medium.ttf` | JetBrains Mono | 500 |

Each is a static instance of the variable font, made with fontTools. Inter and JetBrains Mono come
from github.com/google/fonts, cut to Latin, Latin Extended and common punctuation. Google Sans Flex
comes from github.com/googlefonts/googlesans-flex (the Latin subset published as
@fontsource-variable/google-sans-flex 5.3.5), instanced at width 151, optical size 28, no slant
and no rounding. All three families are
under the SIL Open Font License 1.1; the license texts are in this folder.
