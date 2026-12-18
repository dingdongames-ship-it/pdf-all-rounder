# Automated AAB uploads (Gradle Play Publisher)

The project uses [Gradle Play Publisher](https://github.com/Triple-T/gradle-play-publisher) (GPP) to
push release bundles straight to the **internal testing** track from the command line —
no browser needed after the one-time setup.

## How it works

- Plugin: `com.github.triplet.play` 4.0.0 (version catalog `play-publisher`)
- The plugin is applied **only when** `app/play-service-account.json` exists, so
  builds without the key behave exactly as before.
- GPP's default track is `internal` — exactly the internal-testing channel.
- Release notes are read from `app/src/main/play/release-notes/en-US/internal.txt`.

## One-time setup (verified 2026-08-10)

The setup below was completed and the upload pipeline verified end-to-end
(`publishReleaseBundle` uploaded v1.0.3/code 4 to internal testing). Steps are
kept here in case the machine changes or a second account is needed.

1. **Install the Google Cloud SDK** (gcloud): https://cloud.google.com/sdk/docs/install
   - The installer bundles its own Python; on this machine gcloud needs
     `CLOUDSDK_PYTHON` pointed at the bundled interpreter to bypass the broken
     Windows Store `python` stub:
     ```bash
     export CLOUDSDK_PYTHON="/c/Users/nizam/AppData/Local/Google/Cloud SDK/google-cloud-sdk/platform/bundledpython/python.exe"
     export PATH="/c/Users/nizam/AppData/Local/Google/Cloud SDK/google-cloud-sdk/bin:$PATH"
     ```
2. **Sign in** (one-time browser OAuth — this is a login, not a file download, so
   it works even when downloads are blocked):
   ```bash
   gcloud auth login
   ```
3. **Create the service account + key** (gcloud writes the file straight to disk —
   no browser download needed, which is more reliable than the GCP console key page):
   ```bash
   gcloud iam service-accounts create play-publisher \
     --display-name="Play Publisher"
   gcloud iam service-accounts keys create app/play-service-account.json \
     --iam-account=play-publisher@<PROJECT>.iam.gserviceaccount.com
   ```
4. **Enable the Android Publisher API**:
   ```bash
   gcloud services enable androidpublisher.googleapis.com
   ```
5. **Grant the service account Play access** (browser — only step that must be done
   in Play Console):
   - Play Console → **Users and permissions** (left menu at the **account level**,
     not inside the app — scroll to the bottom under *Settings*)
   - **Invite new user** → paste the service-account email
     (from the JSON `client_email` field)
   - **App permissions** tab → **Add app** → select this app → **Apply**
   - Check **"Release apps to testing tracks"** → **Invite user**
   - Wait 1–2 minutes for propagation.

The JSON key (`app/play-service-account.json`) is gitignored — never commit it.

Alternatively, skip the file and set the `ANDROID_PUBLISHER_CREDENTIALS` env var to the
JSON contents — GPP picks that up when `serviceAccountCredentials` is unset.

## Usage

One command for everything — bump version, build, publish:

```bash
./scripts/release.sh          # bump patch (1.0.3 -> 1.0.4) and publish to internal
./scripts/release.sh --minor  # bump minor (1.1.0)
./scripts/release.sh --major  # bump major (2.0.0)
./scripts/release.sh --dry-run
```

Or the raw GPP tasks:

```bash
./gradlew publishReleaseBundle          # build + upload AAB to internal testing
./gradlew publishBundle                 # all variants (debug/release) to internal
```

GPP builds the release AAB from source, uploads it, and starts the internal-testing rollout.

## Alternative: Fastlane (one-command upload)

A [Fastlane](https://fastlane.tools) setup ships in `fastlane/` as an
alternative to the raw GPP tasks — same service account, same internal-testing
track, with automatic version bumping.

### One-time install (this machine has no Ruby yet)

```bash
# Install Ruby (e.g. RubyInstaller for Windows, or your distro package),
# then inside the project:
cd fastlane
gem install bundler
bundle install          # installs fastlane from the Gemfile
```

### Usage

```bash
bundle exec fastlane bump                # bump patch 1.0.3 -> 1.0.4 (code 5), no build
bundle exec fastlane build               # assemble the release AAB only
bundle exec fastlane upload              # upload the EXISTING AAB to internal (no rebuild)
bundle exec fastlane release             # bump patch -> build -> upload (one command)
bundle exec fastlane release bump:minor  # bump minor -> build -> upload
bundle exec fastlane release bump:major  # bump major -> build -> upload
bundle exec fastlane release skip_bump:true   # build+upload without touching versions
```

What `fastlane release` does:

1. Reads `versionCode` / `versionName` from `app/build.gradle.kts` and bumps
   them (patch by default).
2. Runs `gradlew :app:bundleRelease` (the same R8/minify + 16 KB-aligned
   release AAB the audit verifies).
3. Uploads `app/build/outputs/bundle/release/app-release.aab` to the
   **internal** track with `upload_to_play_store`, reading release notes from
   `app/src/main/play/release-notes/en-US/internal.txt` and marking the
   release `completed` so testers get it immediately.

Credentials come from `fastlane/Appfile` → `app/play-service-account.json`
(the same gitignored key GPP uses). Metadata/screenshots are not touched —
this lane only pushes the binary + changelog, so it can't clobber your Play
listing.

### When to use which

| Tool | Best for |
|------|----------|
| `./scripts/release.sh` | No Ruby installed yet; already verified end-to-end |
| `bundle exec fastlane release` | One command with version bump + upload, richer lane control |
| `./gradlew publishReleaseBundle` | Raw GPP, minimal moving parts |

Both GPP and Fastlane reject an already-used version code — always let the
lane bump the code (never reuse a code that exists on any track).


## Known caveats (verified)

- **`bootstrapListing` fails with "Please migrate to the new publishing API" (403).**
  Google removed the legacy `inappproducts` endpoint GPP's listing bootstrap calls.
  This is **harmless** — the upload path (`publishReleaseBundle`) does not use it.
  Don't use `bootstrapListing` as a credentials sanity check; the publish task itself
  is the real check.
- **Version codes must be unique per app.** Play rejects a code that was already used
  on any track ("Version code is too low or has already been used"). `scripts/release.sh`
  bumps the code automatically; manual publishes need a manual bump.
- **Release notes**: file must be named `release-notes/en-US/internal.txt` (track name).
  The old `alpha.txt` name was renamed to match.

## Related

- Manual walkthrough: `PLAY_CONSOLE_WALKTHROUGH.md`
- Testing checklist: `PLAY_TESTING_CHECKLIST.md`
