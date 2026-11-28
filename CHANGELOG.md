# Changelog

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
