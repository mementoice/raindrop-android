# Raindrop Client (Android)

A Kotlin and Jetpack Compose client for Raindrop.io bookmarks. This first version is the UI only:
every screen runs on in-memory sample data behind a repository interface, and the Raindrop API
comes next.

## Open it

1. In Android Studio, choose **File > Open** and pick this folder (the one with `settings.gradle.kts`).
2. Let Gradle sync. The wrapper downloads Gradle 9.9.3, and Studio installs Android SDK 37 if it's missing.
3. Run the **app** configuration on a device or emulator (Android 8.0, API 26, or newer).
4. On the sign-in screen, paste anything: sample data accepts any token.

To try the share menu, open a page in Chrome, tap **Share**, and pick **Save to Raindrop**.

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

## Screens

| Screen | File | What it does |
|---|---|---|
| Sign-in | `ui/signin` | Paste a test token. OAuth comes later. |
| Collections | `ui/collections` | All, Unsorted, nested collections with counts, Trash. Pull to refresh. |
| Bookmark list | `ui/bookmarks` | Cover, title, site, tags. Pull to refresh, paging, sort. |
| Bookmark detail | `ui/detail` | Opens the page in a Custom Tab; edits title, note, tags and collection; shows highlights; moves to Trash. |
| Add bookmark | `ui/add` | From the + button, and from Android's share menu (`share/ShareActivity`). |
| Search | `ui/search` | Text, plus filters for type and tags. |
| Tags | `ui/tags` | Every tag with its count; a tap lists its bookmarks. |
| Settings | `ui/settings` | Account, image cache, version, sign-out. |

The bottom bar holds Collections, Search and Tags (`ui/navigation/RaindropNavHost.kt`).

## How it fits together

- `data/model/Models.kt`: classes shaped like Raindrop's JSON (`_id`, `{"$id": …}` references,
  system collection ids 0, -1 and -99), so an API client can decode straight into them.
- `data/RaindropRepository.kt`: the one interface the screens use.
- `data/sample/`: the in-memory implementation and its sample content.
- `AppContainer.kt`: builds everything by hand. **To connect the API, swap
  `SampleRaindropRepository` for an API-backed `RaindropRepository` here.** No screen changes.
- `ui/theme/Theme.kt`: every colour, type style and shape. Screens read them through
  `MaterialTheme`, so a new visual design means editing this one file.

## What was checked

The build machine this was made on can't reach Google's Maven repository or the Android SDK
downloads, so the Android build itself has not been run yet. What was run, with the same Kotlin
version:

- The data layer, paging and share-text parsing compiled, and the 14 unit tests in
  `app/src/test` pass (paging, Trash, search filters, tag counts, Raindrop JSON decoding,
  the collection tree, parsing shared text).
- Navigation, Coil, Material 3 and icon calls were checked against those libraries' published
  sources.

Run `./gradlew :app:testDebugUnitTest assembleDebug` after the first sync to confirm the full build.

## Next

- Raindrop API client (Retrofit or Ktor), with the token from `TokenStore`.
- OAuth sign-in in place of the pasted token.
- Store the token with Android Keystore before a release build.
