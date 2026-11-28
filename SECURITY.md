# Security Policy

## Reporting a vulnerability

Please report security issues privately via GitHub Security Advisories for this repository:

https://github.com/JellyGlance/Companion-App/security/advisories/new

Do not open a public issue for vulnerabilities that could put users at risk.

Include steps to reproduce, the app version, and the impact if possible. We aim to acknowledge reports within 7 days.

## Supported versions

Only the latest release gets fixes. The app updates itself from GitHub Releases, and every APK is published with a SHA-256 checksum that the app verifies before installing.

## What the app stores

- Your JellyGlance session token and server address, in the app's private storage.
- If you link Jellyfin, a Jellyfin access token for that link.
- No passwords. Crash reports stay on the device until you choose to share one.
