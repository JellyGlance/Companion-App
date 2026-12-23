<p align="center">
  <img src="assets/jellyglance-icon.svg" width="112" alt="JellyGlance">
</p>

<h1 align="center">JellyGlance Companion</h1>

<p align="center">
  <b>Your Jellyfin server at a glance, on Android.</b><br>
  Streams, requests, statistics, widgets and alerts from your <a href="https://jellyglance.com">JellyGlance</a> server, in a native Kotlin and Jetpack Compose app.
</p>

<p align="center">
  <a href="https://github.com/JellyGlance/Companion-App/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/JellyGlance/Companion-App?style=flat-square&color=8b5cf6&label=release"></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3ddc84?style=flat-square&logo=android&logoColor=white">
  <a href="https://github.com/JellyGlance/Companion-App/releases"><img alt="Downloads" src="https://img.shields.io/github/downloads/JellyGlance/Companion-App/total?style=flat-square&color=0ea5e9"></a>
  <a href="LICENSE"><img alt="MIT licence" src="https://img.shields.io/github/license/JellyGlance/Companion-App?style=flat-square&color=64748b"></a>
  <img alt="54 languages" src="https://img.shields.io/badge/languages-54-f59e0b?style=flat-square">
</p>

<p align="center">
  <a href="https://github.com/JellyGlance/Companion-App/releases/latest"><b>Download the APK</b></a> ·
  <a href="https://docs.jellyglance.com/guide/android-app/">Guide</a> ·
  <a href="https://github.com/JellyGlance/Server">JellyGlance Server</a> ·
  <a href="CHANGELOG.md">Changelog</a>
</p>

---

## Get it

| | |
|---|---|
| **Download** | `JellyGlance-Companion-vX.Y.Z.apk` from [the latest release](https://github.com/JellyGlance/Companion-App/releases/latest) |
| **Verify** | Each APK has a matching `.apk.sha256`: `sha256sum -c JellyGlance-Companion-vX.Y.Z.apk.sha256` |
| **Needs** | Android 8.0 (API 26) or newer, and a JellyGlance server |
| **Updates** | Built in: the app checks GitHub Releases daily, downloads the new APK, checks its SHA-256 and hands it to Android's installer |

On Android, the JellyGlance web dashboard's "Get the app" button links to the same release page.

## Set up in three steps

1. **Install** the APK and allow installs from your browser or file manager when Android asks.
2. **Add your server**: type the address you open JellyGlance on in a browser, or scan the **Set up the app** QR code from the server's *Settings → Notifications → Mobile app* page (or the *Set up another phone* code in another phone's app settings).
3. **Sign in** with your JellyGlance account, by password or Jellyfin Quick Connect.

## Features

### Home and widgets
- Home shows server health, what's playing, today's numbers, Quick actions, peak hours, disk runway, upcoming releases, recently added and pinned cards. Cards can be reordered and collapsed.
- **10 home-screen widgets**: At a glance, Now playing, Pending requests (with Approve all), Server health, Server load, Recently added, Upcoming, Downloads, Tonight and Storage. Each comes in dark, light or Material You, with a preview in the widget picker.
- A Quick Settings tile, launcher shortcuts, and custom Quick actions with pinned Jellyfin tasks.

### Notifications
- Card-style alerts for new streams (with device logos), requests (Approve, Decline or Approve all from the notification), transcodes, low disk space, new episodes of shows you follow, server problems, a daily digest and a weekly recap.
- "Follow live" keeps a stream's progress in its notification, and the opt-in **Instant alerts** connection delivers stream alerts within seconds.
- Quiet hours, a check interval of 15 minutes to 3 hours, and an alert history of everything that came in and what you did about it.
- Admins can jump to the server's own notification settings (Discord, email and webhooks) from *Settings → Notifications*.

### Streams
- Every session with poster, viewer, device, progress and whether it's direct play or a transcode.
- Send an on-screen message, pause, seek, stop with a reason, or message and stop every stream at once. The app tells you when a client can't take remote commands.

### Requests
- Discover and search Seerr, then request movies or seasons, with quick picks for all, missing or latest seasons.
- Title pages show the tagline, ratings, runtime, genres, studios, links, a cast row and **More like this**. Tap anyone in the cast to open their person page with a photo, biography and filmography.
- Manage the queue: search, sort and filter, approve, decline or retry one or many, edit server, profile, folder, tags and 4K, plus reported issues and request rules.

### Activity and statistics
- Play history with profile pictures and device logos, viewer profiles, a timeline, transcodes and recently added.
- Statistics: Overview, Calendar, This week against last week, Recap, Taste map, Up next, Library health, Missing episodes (with a Sonarr search), Streams and Devices.
- Library title pages with ratings, cast, seasons and episodes, recent plays, and **Open in Jellyfin app**.

### Admin
Accounts whose JellyGlance role has the Settings permission get an Admin tab: tasks, downloads, webhooks, integrations, backups, Wizarr invites, Jellyfin devices, plugins and scheduled tasks, the repair hub, API keys and library tracking.

### Everywhere else
- **Several servers** with a switcher. A `jellyglance://setup` link or QR code adds a server or switches to it.
- **Read-only mode** hides and refuses every action. **App lock** uses fingerprint, face or screen lock. **Offline mode** shows the last saved data when the server can't be reached.
- Settings backup and restore, "Share to JellyGlance" from IMDb, TMDB, Letterboxd or a browser, and calendar export of upcoming releases.
- All 55 JellyGlance themes or your web theme, Material You, and a side rail on tablets.
- **54 languages**: English plus 53 translations.

## Compatibility

| Server | What you get |
|---|---|
| **JellyGlance 1.4.5+** | Everything, including person pages, More like this, server-side sign-out, and clearer errors through the server's capabilities and error codes |
| **Older JellyGlance** | Everything else. The app reads what the server supports and hides or falls back for the rest |

Signing out of the app also ends that session on the server, so it disappears from the server's list of signed-in devices.

## Privacy and security

- Set-up links and QR codes carry only the server address (and, from another phone, display preferences). API keys, passwords and sign-in tokens are never in them.
- Sign-in tokens and keys are stored encrypted with the Android Keystore. App sign-ins last 7 days and renew themselves (12 hours on servers older than 1.4.4).
- On Android 11 and newer, Stop all and turning off read-only mode need your fingerprint, face or screen lock, tied to a hardware-backed key.
- Self-signed certificates are opt-in and pinned on first use, so a different certificate is refused afterwards.
- The app talks only to your own server and, for updates, to GitHub Releases. There's no analytics or tracking.

## How it talks to JellyGlance

Once you're signed in, the app uses your JellyGlance session (a Bearer token) on the same routes as the web dashboard. It identifies itself with an `X-Client` header and reads `/api/getconfig` for the server's capabilities. An API key still works for the widget routes. Linking Jellyfin with Quick Connect lets stream controls go to Jellyfin directly.

## Build from source

Requires JDK 17 and the Android SDK (platform 35).

```bash
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest lintDebug
./gradlew assembleRelease      # signed when keystore.properties exists, else debug-signed
```

`keystore.properties` (gitignored):

```properties
storeFile=keystore/jellyglance-release.jks
storePassword=...
keyAlias=jellyglance
keyPassword=...
```

For a test server with the same invented data on every run, start the demo in the [Server repo](https://github.com/JellyGlance/Server) with `npm run demo` (port 3456, read-only). From the emulator, set `DEMO_PUBLIC_URL=http://10.0.2.2:3456` and use `http://10.0.2.2:3456` as the address.

## Contributing

Issues and pull requests are welcome. Please keep new text translatable: add strings to `res/values`, and the CI lint fails on missing translations. Run `./gradlew testDebugUnitTest lintDebug` before opening a PR. Security issues: see [SECURITY.md](SECURITY.md).

## Licence

MIT, see [LICENSE](LICENSE). Brand logos from [Simple Icons](https://simpleicons.org) (CC0), and Poppins under the SIL Open Font License.

Part of the [JellyGlance](https://jellyglance.com) project · [Docs](https://docs.jellyglance.com) · [Server](https://github.com/JellyGlance/Server)
