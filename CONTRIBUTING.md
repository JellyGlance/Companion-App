# Contributing to JellyGlance Companion

Thanks for helping. A few things keep the app and the repo healthy:

## Branches and pull requests

- `main` is protected: changes go in through pull requests, and the required checks must pass.
- Branch from `main` with a short name such as `fix/request-approve` or `feat/watch-tile`. Merged branches are deleted automatically.
- PR titles follow [Conventional Commits](https://www.conventionalcommits.org/): `feat:`, `fix:`, `chore:`, `docs:` …
- One focused change per PR, with screenshots for UI changes.

## Checks (run by the JellyGlance bots)

- **JellyGlance Check Bot · Quality**: Gradle wrapper validation, Android lint, unit tests, debug build.
- **JellyGlance Security Bot · Secrets / Security**: Gitleaks, a guard against committed keystores or credentials, dependency review, Trivy.
- **Security**: CodeQL (Kotlin and workflows), Trivy and OSV results in the Security tab.
- **Workflow Lint**: actionlint on the workflows.

Run the same locally before pushing:

```bash
./gradlew lintDebug testDebugUnitTest assembleDebug
```


## Translations

Tab names, page titles and common buttons reuse the JellyGlance web translations. After the web's `locales` change, regenerate them with `python3 tools/sync-translations.py <folder of locale .json files>`.

## Dependencies

Renovate (as JellyGlance Security Bot) opens dependency PRs daily. Patch and minor `chore` updates merge themselves once the checks pass; majors wait for approval on the Dependency Dashboard issue.

## Releases

See "Releasing" in the README: bump the version, add a `CHANGELOG.md` section, tag `vX.Y.Z`. The Release Bot builds, signs and publishes; Discord gets the announcement.

## Secrets

Never commit keystores, `keystore.properties`, `local.properties`, tokens or server addresses. The Secrets check fails the build if you do.
