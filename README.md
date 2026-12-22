<p align="center"><img src="assets/jellyglance-icon.svg" width="120" alt="JellyGlance"></p>

# JellyGlance Companion for Android

The official Android app for [JellyGlance](https://jellyglance.com), built with Kotlin and Jetpack Compose: your Jellyfin server's streams, stats, requests, libraries and health in your pocket.

## Features

**Everyday**
- **Home**: health, what's playing, today's numbers, quick actions, peak hours, disk runway, upcoming releases, recently added and pinned widgets. Shows the last saved data when the server can't be reached.
- **Streams**: every session with poster, viewer, device and progress. Send an on-screen message (the web's presets), stop now or stop with a reason, and pause/resume when Jellyfin is linked. Tells you when a client (e.g. Jellyfin Roku) can't take remote commands.
- **Requests**: Discover and search Seerr, request movies and seasons, and manage the queue: search, sort, filter by person/type/status, approve / decline / retry one or many, edit server, profile, folder, tags, 4K and seasons, reported issues, and request rules with per-person limits and auto-approve.
- **Activity**: play history with profile pictures and coloured device logos, Statistics (Overview, Calendar, This week, Recap, Taste map, Up next, Library health, Missing episodes, Streams, Devices), viewer profiles, Timeline, Transcodes and Recently added.
- **Title pages**: ratings (IMDb, Rotten Tomatoes, TMDB), seasons and episodes, play history, and "Open in Jellyfin app", which jumps the Jellyfin app on the phone straight to that title.
- **My Glance**: now playing, continue watching, watchlist, favourites, achievements, goals and your requests.

**Admin** (accounts whose JellyGlance role has the Settings permission get an Admin tab: Owner and Admin by default)
- JellyGlance tasks, downloads, webhooks, integrations, backups, Wizarr invites, Jellyfin devices and plugins.
- Repair hub, reported issues, Jellyfin scheduled tasks, task logs, API keys, library tracking and activity-monitor intervals.

**Android**
- Sign in with your JellyGlance account (password or Jellyfin Quick Connect).
- Home-screen widgets: at a glance, Now playing, Pending requests (Approve and Approve all), Server health, Server load, Recently added, Upcoming, Downloads, Tonight and Storage, in dark, light or Material You.
- Quick Settings tile, launcher shortcuts, and notifications for server problems, new streams, new requests (Approve / Decline from the notification), transcodes, low disk space, new episodes, a daily digest and a weekly recap, with quiet hours and an alert history.
- Several servers with a switcher, a QR code to set up another phone, settings backup, read-only mode and an offline mode.
- "Share to JellyGlance" from IMDb, TMDB, Letterboxd or a browser to request a title.
- Add upcoming releases to your calendar.
- App lock (fingerprint, face or screen lock), side rail on tablets, all 55 JellyGlance themes or your web theme, Material You.
- Updates itself from GitHub Releases, checking each download against its SHA-256.

## Install

Download `JellyGlance-Companion-vX.Y.Z.apk` from [Releases](https://github.com/JellyGlance/Companion-App/releases), open it on your phone and allow installing from that source. On first launch, sign in with your JellyGlance account.

After that the app keeps itself up to date: it checks the latest release daily (and when Home opens), shows "Update now", downloads the APK, checks it against the release's `.sha256`, and hands it to Android's installer. Settings > About > App updates has "Check now" and the automatic-check switch.

## Build

Requires JDK 17 and the Android SDK (platform 35).

```bash
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease      # signed when keystore.properties exists, else debug-signed
./gradlew testDebugUnitTest
```

`keystore.properties` (gitignored):

```
storeFile=keystore/jellyglance-release.jks
storePassword=...
keyAlias=jellyglance
keyPassword=...
```

## How it talks to JellyGlance

Signed in, the app uses your JellyGlance session (a Bearer token) on the same routes the web dashboard uses; an API key still works for the widget routes. Streams can also be controlled through Jellyfin directly once you link Jellyfin with Quick Connect (Settings or a title's menu).

Part of the JellyGlance project. Full guide: [Android app](https://docs.jellyglance.com/guide/android-app/) in the JellyGlance docs. MIT licensed. Brand logos from [Simple Icons](https://simpleicons.org) (CC0), Poppins under the SIL Open Font License.
