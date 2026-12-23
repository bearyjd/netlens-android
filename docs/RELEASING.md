# Releasing NetLens

## Prerequisites

- Release keystore configured in `local.properties` or the environment variables below
- `gh` CLI authenticated for GitHub Releases
- Google Play Console access (for Play Store)

## Signing Configuration

<!-- AUTO-GENERATED from app/build.gradle.kts and .github/workflows/ — regenerate with /update-docs. -->

Resolution is **per field, not all-or-nothing** (the `signingConfigs` block in `app/build.gradle.kts`): each key is read from `local.properties` first, and falls through to its environment variable when the property is absent *or blank*. So a half-filled `local.properties` silently takes some values from one source and some from the other.

| Variable | `local.properties` key | Required for | Description |
|---|---|---|---|
| `RELEASE_STORE_FILE` | `release.storeFile` | Local release builds | Path to the keystore file |
| `RELEASE_STORE_PASSWORD` | `release.storePassword` | Local release builds | Keystore password |
| `RELEASE_KEY_ALIAS` | `release.keyAlias` | Local release builds | Signing key alias |
| `RELEASE_KEY_PASSWORD` | `release.keyPassword` | Local release builds | Key password |
| `RELEASE_KEYSTORE_BASE64` | — | CI only | Base64 keystore, decoded to a temp file by `release.yml` / `play-publish.yml`, which then sets `RELEASE_STORE_FILE` |

`local.properties` is ignored by git, so signing values kept there stay on that machine. All five variables are GitHub Actions secrets.

**Failure signal:** if `assembleRelease` produces `*-unsigned.apk`, the signing config resolved to nothing. That means the env wiring is wrong — fix it, do not push. A signed local build is the pre-flight for any release.

CI never exposes these on pull requests: `ci.yml` builds release artifacts deliberately unsigned in its `release-build` job.

## Version Bump

Use the GitHub Actions workflow **or** bump manually:

### Automated (recommended)
1. Go to Actions > "Bump Version & Release" > Run workflow
2. Select bump type: `patch`, `minor`, or `major`
3. Prepare both sets of release notes before dispatch. The workflow updates
   `gradle.properties`, commits, tags, and pushes.
4. The `v*` tag triggers the signed Release workflow, then a completed Google
   Play production upload after the release build succeeds

### Manual
```bash
# Example only: replace both values with the candidate's version and code.
netlens.versionName=1.8.0
netlens.versionCode=28

# Commit and tag
git add gradle.properties
git commit -m "chore: bump version to 1.8.0"
git tag v1.8.0
git push && git push --tags
```

The tag, `gradle.properties`, and the dated changelog section must agree. The automated bump
validates both sets of notes before committing or tagging. The tagged Release workflow validates
them again, before building or publishing.

### Release notes (before tagging)

1. Compare the previous release tag with the candidate. Move **only** changes in that candidate
   from **Unreleased** into its dated section in `CHANGELOG.md`, update the comparison links,
   and leave local experiments and roadmap work out.
2. Add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` on the commit that will
   be tagged. Summarize the user-visible changes in no more than
   [500 Unicode characters](https://support.google.com/googleplay/android-developer/answer/9859348);
   keep full details in the Markdown changelog. This file feeds Play and F-Droid.
3. If a feature introduces a new network destination or new stored data, update the
   [privacy policy](PRIVACY_POLICY.md), verify the channel disclosures, and update store copy
   only for features shipping in the candidate.

For a manual release, run `python3 tools/check_release_notes.py --tag v<versionName>` after
setting the planned version and code in `gradle.properties` and before creating the tag.
This checks the files and format, not whether the notes cover everything in the candidate.

## Channel Checklist

### GitHub Releases

Fully automated via CI:
1. Push a `v*` tag (or use the bump workflow)
2. `.github/workflows/release.yml` builds signed Android artifacts for the
   authenticated CI artifact store
3. GitHub Releases publish auto-generated notes plus `app-foss-release.apk` only (the
   F-Droid reproducible-build recipe needs it). Never attach the gplay APK or an AAB,
   and never sideload the FOSS APK over a Play install: it cannot update through Play
   App Signing
4. A successful tagged release automatically invokes the completed production
   Play upload; manual Play Publish dispatches are restricted to test tracks
5. Edit the release on GitHub to add highlights if needed

### F-Droid

NetLens is [listed on F-Droid](https://f-droid.org/packages/com.ventouxlabs.netlens/).
The [live fdroiddata recipe](https://gitlab.com/fdroid/fdroiddata/-/blob/master/metadata/com.ventouxlabs.netlens.yml)
is authoritative; this repo's `fdroid/` files are historical submission references.

1. Check that the tagged GitHub release has the FOSS APK and the version-code note.
2. Check the live recipe and package listing after tagging. F-Droid builds independently and
   a new GitHub or Play release does not prove that F-Droid already offers it.
3. If the recipe needs a correction, propose it in fdroiddata and verify the reproducible build.
   Updating the reference file in this repository does not update F-Droid.

### Google Play Store

1. Ensure `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` exists
2. Push the `v*` tag (or use **Bump Version & Release**); this automatically
   invokes the completed production upload after the signed Release job succeeds
3. Confirm both the Release and called Play Publish jobs are green
4. Use manual **Play Publish** only for deliberate internal, alpha, or beta testing

**Required Play Store assets** (one-time setup):
- App icon: 512x512 PNG
- Feature graphic: 1024x500 PNG
- Screenshots: 2-8 phone screenshots, no alpha, long side at most twice the short side. The current set and how
  to retake it are in [play-store.md](play-store.md#capturing-phone-screenshots)
- Privacy policy URL pointing to `docs/PRIVACY_POLICY.md` on GitHub or its hosted equivalent
- Content rating questionnaire completed in Play Console

## Post-Release

1. Verify the tagged commit contains the dated changelog section and matching Fastlane note.
2. Verify the GitHub Release contains notes and only `app-foss-release.apk`; the gplay
   APK and AABs stay in the authenticated CI artifact store
3. Check Play Publish and F-Droid status separately; record the observed versions in the release handoff.
