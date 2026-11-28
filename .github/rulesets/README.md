# Branch rulesets

The rulesets on `main`, kept here so they can be re-applied. Same as JellyGlance/Server.

- `main.json`: no deletion or force-push, changes only through pull requests (no approval needed).
- `require-checks.json`: the bot checks must pass before merging. Apply it after the checks have run once.

```bash
gh api -X POST repos/JellyGlance/Companion-App/rulesets --input .github/rulesets/main.json
gh api -X POST repos/JellyGlance/Companion-App/rulesets --input .github/rulesets/require-checks.json
```
