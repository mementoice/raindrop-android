# Raindrop Client (Android)

A Kotlin and Jetpack Compose client for Raindrop.io bookmarks. It talks to the Raindrop REST API
with a personal test token, keeps an offline copy in Room so lists open at once, and has a demo
mode on built-in sample data.

## Open it

1. In Android Studio, choose **File > Open** and pick this folder (the one with `settings.gradle.kts`).
2. Let Gradle sync. The wrapper downloads Gradle 9.9.3, and Studio installs Android SDK 37 if it's missing.
3. Run the **app** configuration on a device or emulator (Android 8.0, API 26, or newer).
4. Sign in with a test token: on app.raindrop.io open **Settings > Integrations**, create an app,
   open it and copy its **Test token**, then paste it on the app's sign-in screen. Or tap
   **Try with sample data** for demo mode.

To try the share menu, open a page in Chrome, tap **Share**, and pick **Save to Raindrop**. The link goes straight to Unsorted, with a toast when it's saved.

## Versions

Checked on 2026-12-06. All live in `gradle/libs.versions.toml`.

| | |
|---|---|
| Android Gradle plugin | 9.5.3 (built-in Kotlin, so no `kotlin-android` plugin) |
| Kotlin | 2.5.0 |
| Gradle | 9.9.3 |
| Compose BOM | 2026.11.01 |
| compileSdk / targetSdk / minSdk | 37.1 / 37 / 26 |
| Navigation Compose | 2.10.2 (type-safe routes) |
| Lifecycle | 2.11.1 |
| Coil | 3.6.3 |
| Haze (frosted nav bar, Apache-2.0) | 2.2.0 |
| Baseline Profile plugin / profileinstaller | 1.5.0 / 1.4.1 |

## Screens

| Screen | File | What it does |
|---|---|---|
| Sign-in | `ui/signin` | Paste a test token. OAuth comes later. |
| Collections | `ui/collections` | All, Unsorted, nested collections with counts, Trash. Pull to refresh. The top bar has Search and a light/dark switch. |
| Bookmark list | `ui/bookmarks` | Cover, title, site, tags. Pull to refresh, paging, sort. All, Links, Articles, Videos and the other types are tabs you can swipe between. |
| Bookmark detail | `ui/detail` | Opens the page in a Custom Tab; edits title, note, tags and collection; shows highlights; moves to Trash. |
| Add bookmark | `ui/add` | A sheet over the current screen, from the + button. Suggests tags already used on the same site. Android's share menu (`share/ShareActivity`) saves straight to Unsorted instead. |
| Search | `ui/search` | Text with matches marked, plus Type, Tag and Collection filters and recent searches. |
| Tags | `ui/tags` | Every tag with its count; a tap lists its bookmarks. |
| Settings | `ui/settings` | Account, image cache, version, sign-out. |

The bottom bar holds Collections, Tags and Settings (`ui/navigation/RaindropNavHost.kt`). Search opens from the Collections top bar.

## Design

Warm paper (#F7F4EE) in light and charcoal (#121211) in dark, with one vermilion accent kept for
things you press. Page titles are set in wide Google Sans Flex, everything else in Inter, and domains, dates and
counts in JetBrains Mono. Every row has a cover; while a picture loads, or when there is none,
the site's first letter shows on the collection's muted tint.

The fonts are bundled in `res/font` (static instances, Latin subset, about 800 KB together), so
nothing swaps in after the first frame. Their licences are in `third_party/fonts`.
Icons are [Phosphor](https://phosphoricons.com) (MIT), Regular weight with Fill for selected
states, generated into `ui/icons/Phosphor.kt`; see `third_party/phosphor`.

## Speed and smoothness

- **Judge it on the release APK.** Debug builds run Compose unoptimised and feel noticeably
  slower. The release build has R8 full mode with resource shrinking, a Baseline Profile and
  profileinstaller. CI signs the release build with the private release key (see Updates below),
  so each new build installs over the last. The debug build installs as a separate app ("com.dinesh.raindrop.debug").
- Lists: stable keys and `contentType` on every lazy list, skeleton rows while the first page
  loads, `animateItem` on collection rows.
- State: UI state classes are `@Immutable`, `compose-stability.conf` marks the models, lists and
  `Instant` as stable, strong skipping is on (Kotlin 2.x default), and screens collect with
  `collectAsStateWithLifecycle`.
- Threads: repository work runs off the main thread; Coil decodes and sizes images off it too.
- Images: one Coil loader with a 25% memory cache and a 256 MB disk cache (`RaindropApplication`).
- Motion: Material 3 shared axis between screens, fade through between tabs, the cover flies
  from the list row into the detail screen (shared element), and predictive back is on.
  The detail screen draws at once from the copy the list already has (`RaindropRepository.peek`).
- Edge to edge with insets handled per screen; haptics on refresh, toggles, filters, save and delete.

### Baseline Profile

`app/src/main/baselineProfiles/baseline-prof.txt` is a starter profile covering the app's own
code. For a profile shaped by real use, attach a phone or emulator (Android 9 or newer) and run:

```
./gradlew :app:generateReleaseBaselineProfile
```

`baselineprofile/` walks the main paths (start, collections, a list, a bookmark, search) and
writes the result to `app/src/release/generated/baselineProfiles/`. Commit that folder.

## How it fits together

- `data/model/Models.kt`: classes shaped like Raindrop's JSON (`_id`, `{"$id": …}` references,
  system collection ids 0, -1 and -99), so an API client can decode straight into them.
- `data/RaindropRepository.kt`: the one interface the screens use.
- `data/sample/`: the in-memory implementation and its sample content.
- `AppContainer.kt`: builds everything by hand. **To connect the API, swap
  `SampleRaindropRepository` for an API-backed `RaindropRepository` here.** No screen changes.
- `ui/theme/Theme.kt`: every colour, type style, shape and collection tint. Screens read them
  through `MaterialTheme`, so a new visual design starts in this one file.
- `ui/motion/Motion.kt`: screen transitions and the shared cover.

## What was checked

The build machine this was made on can't reach Google's Maven repository or the Android SDK
downloads, so the Android build itself has not been run yet. What was run, with the same Kotlin
version:

- The data layer, paging and share-text parsing compiled, and the 14 unit tests in
  `app/src/test` pass (paging, Trash, search filters, tag counts, Raindrop JSON decoding,
  the collection tree, parsing shared text).
- Navigation, Coil, Material 3 and icon calls were checked against those libraries' published
  sources.

GitHub Actions builds on every push to `main` and `dev` (`.github/workflows/android.yml`), the same way as
the Arc app: one job that builds the signed, R8-shrunk release APK and uploads it as `app-release`.

## Updates

Each version tag is published as a GitHub Release with the APK attached (see Versions and
releases below). **Settings > Check for updates** asks
GitHub for the latest release, downloads the APK into the app's cache, opens Android's installer
(the first time, Android asks to allow installs from this app) and deletes the file on the next
start. The code is in `platform/AppUpdater.kt`.

### Versions and releases

Work goes on the `dev` branch, and branch pushes build an APK (an Actions artifact) without
publishing anything. The version lives in the `VERSION` file. When `main` holds a version that has
no release yet, its build becomes that release: CI creates the `v1.2.3` tag, uses it as the app's
`versionName` (Settings shows "Version 1.2.3"), and publishes a GitHub Release named `1.2.3` with
the APK attached as `<app>-1.2.3-<versionCode>.apk`. Pushing a `v1.2.3` tag by hand also releases.
The `versionCode` is still the Actions run number, so it always rises and updates install over
older builds; the in-app updater compares by it. Builds not made from a tag show
"Development build".

Versions follow semantic versioning, starting at `v1.0.0`: bump the patch (`1.0.1`) for fixes
and small tweaks, the minor (`1.1.0`) for new features, and the major (`2.0.0`) only for a big
redesign. To release: raise `VERSION` on `dev`, then merge `dev` into `main`.

The first version tag also publishes a one-off `build-<versionCode>` release, because builds
from before version tags only look for `build-<number>` releases. Older `build-*` releases are
removed once version releases exist.

The release key is private. It exists only as two GitHub Actions secrets:
`RELEASE_KEYSTORE_BASE64` (the PKCS12 keystore, base64, key alias `release`) and
`RELEASE_KEYSTORE_PASSWORD`. Without them, as on pull requests, the release build falls back to
the test key in `signing/` and nothing is published. Android only installs an update signed with
the same key as the installed app, so a lost key means one uninstall and a fresh install.
Unit tests and the emulator smoke test (`scripts/smoke-test.sh`) no longer run in CI; run
`./gradlew testDebugUnitTest` locally when they're wanted. The lint pass inside release builds is
off for speed; run `./gradlew lint` when it's wanted.

## How the data layer works

- `data/api/RaindropApi.kt`: one function per REST call, on OkHttp, decoding straight into the
  models. A `RateLimiter` keeps it under Raindrop's 120 requests a minute and waits out a 429.
- `data/cache/`: a Room database holding the last answer for each list, collection set, tag list
  and bookmark. Screens draw from it first, then from the network; offline, reads fall back to it.
- `data/api/ApiRaindropRepository.kt`: the API plus the cache behind `RaindropRepository`.
- `data/SessionRepository.kt`: sends calls to the account, or to sample data in demo mode.
- `data/auth/DataStoreTokenStore.kt`: the token, in DataStore in app-private storage. It is never
  logged and is not in this repo; signing out forgets it and the offline copy.

## Next

- OAuth sign-in in place of the pasted token.
- Store the token with Android Keystore before a release build.
