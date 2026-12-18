# Changelog

## v1.0.8

Stay signed in for days instead of hours, get alerts within seconds, and a new app icon.

### Sign-in

- The app now signs in for 7 days instead of 12 hours, and renews the sign-in by itself while you use it, so you're no longer signed out twice a day.
- The renewal happens when you open the app and in the background check. Your role and permissions are checked again each time, so a disabled account still can't stay signed in.
- Needs the latest JellyGlance server (with sign-in renewal). With an older server the app works as before: a 12 hour sign-in and a warning shortly before it ends.

### Notifications

- New **Instant alerts** option in Settings → Notifications. New streams show up within seconds, and new requests and server alerts within a minute, instead of every 15 minutes.
- It keeps a live connection to your server open, so it uses more battery and shows a silent notification while it's on. It starts again by itself after the phone restarts.
- For alerts while the phone is asleep, also set JellyGlance's battery use to Unrestricted in Android's app settings.

### App lock

- The app lock now waits 5 minutes away before asking again, instead of 30 seconds.

### Look

- New app icon, the same one JellyGlance uses when you install the web dashboard.

### Upgrading

- **Sign-in:** after updating the server, you're moved to a 7 day sign-in at the next renewal; no need to sign in again.
- **Instant alerts:** off by default. Turn it on in Settings → Notifications.

## v1.0.7

Sign-in is more reliable, tokens on the phone are encrypted, and the app now follows the role and permissions set on your JellyGlance server.

### Sign-in and accounts

- You are only signed out when JellyGlance itself rejects the sign-in: an expired or invalid session, a disabled account, or a wrong API key. A "you don't have permission" answer, such as an admin-only widget on Home, no longer signs you out.
- If the session is rejected, cached screens and the offline copy are cleared. The cache is kept separately for each account and server, so you don't see another person's data after switching or signing in again.
- Your API key, session and Jellyfin link are stored encrypted with a key in the phone's secure hardware (Android Keystore). Existing installs are upgraded automatically the first time you open this version.

### Permissions

- The app reads your role and permissions from the server, so a change made under Users in the web dashboard shows up in the app.
- The Admin tab is shown when your role has the Settings permission (Owner and Admin by default; a custom role can have it too).
- Approving or declining requests, stopping a stream and refreshing a title in Jellyfin still need an Owner or Admin account, the same as on the web dashboard.

### Connection

- If the server address is plain http://, a warning explains that your sign-in and API key travel unencrypted. http:// stays allowed on a home network or VPN; use https:// for anything reachable from the internet.
- When the server is busy and asks you to wait, the app backs off for the time it gives and then retries, instead of immediately trying again.

### About the app

- The README and the setup screen now describe Companion as the official JellyGlance Android app.

### Upgrading

- Stay signed in after the update. Tokens already on the phone are encrypted the first time you open this version; you shouldn't need to sign in again.

## v1.0.6

Richer notifications you can act on, and a security hardening pass across certificates, in-app updates, the app lock and the repo's automation.

### Notifications

**Stream alerts**
- Each stream gets its own notification: "Alice is watching Severance", with the show's poster and the viewer's profile picture in a ring.
- Shows the episode (S2E5 · name), device, Direct play or Transcode, quality (4K, 1080p…), how far in, and whether it's paused.
- Expand it to see the episode still, or the film's backdrop.
- Admins get two buttons:
  - **Message**: type a reply right in the notification and it pops up on the viewer's screen. Hidden for clients that can't show messages (such as Roku).
  - **Stop**: shows the viewer a short notice, then ends the stream.
- Both buttons ask you to unlock the phone first.
- The stream's notification stays after you message or if something fails, so you can message again or retry. A short separate notification confirms what happened.
- Notifications are removed when the stream ends, and several streams are grouped under "3 people are watching".

**Request alerts (admins)**
- New requests show the poster with the requester's profile picture, and the backdrop when expanded.
- Shows type, year, genres, rating and 4K.
- **Approve** and **Decline** now ask you to unlock the phone first.
- Grouped together when several arrive.

**Ready to watch**
- Same artwork and details, including your profile picture. Tap to open the title.

**Reliability**
- A missing poster never holds an alert back; it's sent without the picture.
- Alerts aren't sent or marked as sent if Android stops the background check partway.
- Overlapping background checks no longer leave a stale stream notification, with its Stop button, behind after the stream ends.

### Security

**Self-signed certificates**
- "Allow self-signed certificates" used to accept *any* certificate. Now the app trusts your server's own certificate the first time it connects, and refuses any other after that, so nobody in the middle can swap theirs in.
- Servers with a normal (CA-signed) certificate are checked as usual.
- Applies to the app and to the live updates connection.
- Every connection is held to the first certificate seen, including "Test connection" and the first requests after setup.
- Changing the server address, or switching the option off and on, forgets the remembered certificate.
- If the certificate changes, the app explains it and tells you how to trust the new one.
- Settings and setup describe what the option now does.

**In-app updates**
- An update is only installed when it:
  - comes from a GitHub release of this app with a matching SHA-256 checksum;
  - is this app;
  - is newer than the installed version;
  - is signed with the same JellyGlance key.
- Anything else is deleted before it reaches Android's installer.
- Works on Android 9, which needs an extra step to read an update's signature.

**App lock**
- On Android 11 and newer, unlocking must also unlock a key in the phone's secure hardware, so the lock can't be passed by faking a successful fingerprint.
- If your screen lock or fingerprints change, a new key is set up automatically.
- Android 8 to 10 work as before.

### Repository and build

- Every workflow is read-only by default; write access is given only to the job that needs it (Release, Security, Stale, Delete merged branch, Welcome).
- Build-time test tools updated to patched Netty 4.1.137, Guava 33.7.2, protobuf 3.25.5 and commons-io 2.14.0, clearing 21 high and critical scanner alerts. These only run on the build machine and were never in the APK.
- Test-only org.json updated to 20260719 (CVE-2026-59171).

### Upgrading

- **Self-signed servers:** the first connection after updating remembers your server's current certificate. If you replace it later, turn "Allow self-signed certificates" off and on again in Settings.
- **In-app updates:** release APKs now always come with a checksum file, which the app requires.
- **New stream alerts:** turn on "New streams" in Settings → Notifications. Alerts still arrive with the background check, every 15 minutes or more.

## v1.0.5

- Play on another device: start any movie, episode or season on your TV, a browser or another phone (needs the Jellyfin link), and remote controls for streams: back/forward 30s and previous/next episode.
- "Ready to watch" notifications when something you requested lands in Jellyfin; tap to open it.
- Season options: mark a season watched or unwatched, play it elsewhere, see missing episodes and ask Sonarr to search.
- Search everything from Home: titles (in your library or to request), people, and every screen and setting.
- Home layout: choose which sections Home shows and in what order (Settings > Home layout).
- Live updates: Streams and Home update from JellyGlance's live session feed while the app is open.
- Tablets: Requests shows the list and the selected request side by side.
- Android TV: the app appears in the TV launcher with its own banner and works with a remote.
- Languages: tabs, titles and common buttons in the 50+ languages JellyGlance's web dashboard supports, with a language picker in Settings > Appearance.
- Episodes: tap any episode on a series page for its still, description and rating, Open in Jellyfin app (straight to that episode), Watched / Unwatched / Favourite, Refresh metadata, Jellyfin web, IMDb and who played it.
- "Open in Jellyfin app" now restarts the Jellyfin app's screen, so a Jellyfin app left in the background reconnects and the jump works first time.
- Crash reports (opt-in, Settings > Privacy & security): if the app crashes it keeps a report on the phone, with server addresses and anything that looks like a token removed, and offers to open a prefilled GitHub issue or share it next time. "Copy diagnostics" is there too.
- Expired sign-ins: a warning an hour before a Jellyfin-based session ends, a clean sign-in prompt when it does, and a notification so widgets, notifications and Approve buttons don't fail silently. Widgets show "Signed out".
- Faster screens: Home, Requests, Statistics and Me show their last data straight away and refresh in the background.
- Fixed five places that read a setting once instead of following it (found by Android lint).
- Repo: JellyGlance Check, Security and Release bots, CodeQL / Trivy / OSV scans, Renovate, auto-merge for bot updates, labels, Discord notifications and protected `main`, matching the other JellyGlance projects.

## v1.0.0

First public release of JellyGlance Companion for Android.

- Sign in with your JellyGlance account (password or Jellyfin Quick Connect).
- Home, Streams, Requests, Activity, Admin and Me tabs, with the JellyGlance themes and branding.
- Streams: send messages, stop (with a reason), pause/resume via a linked Jellyfin.
- Requests: discover, request, and manage the queue (bulk approve/decline/retry, edit, issues, rules with per-person limits).
- Statistics: Overview, Recap, Taste map, Up next, Library health, Streams and Devices.
- Admin: tasks, downloads, webhooks, integrations, backups, invites, devices, plugins, Repair hub, Jellyfin scheduled tasks, logs, API keys, library tracking and activity monitor.
- Title pages with ratings, seasons/episodes, history and "Open in Jellyfin app".
- Widgets (at a glance, Now playing, Pending requests, Server health), Quick Settings tile, notifications with Approve/Decline, Share to JellyGlance, add to calendar, app lock, tablet side rail, offline cache.
- In-app updates from GitHub Releases with checksum verification.
