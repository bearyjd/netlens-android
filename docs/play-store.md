# Google Play — `com.ventouxlabs.netlens`

NetLens was renamed from `com.ventoux.netlens` to `com.ventouxlabs.netlens` in
v1.1.3. Google Play **cannot change an existing app's applicationId**, so the
renamed build is a **brand-new app/listing**. The old `com.ventoux.netlens`
listing keeps its reviews and install base and will not receive the renamed
build — existing users must install the new app fresh.

This doc has two parts:
1. Ready-to-paste **store listing copy** for creating the new app.
2. The **fastlane supply** automation set up in this repo for future releases.

> **Distribution policy:** Google Play distributes the Play build. GitHub Releases
> provide notes and the FOSS APK, and F-Droid independently builds the FOSS flavor.
> Play App Signing uses a different key, so do not install the GitHub APK over a
> Play-installed app or use it as a Play update.

---

## 1. New listing copy (paste into Play Console)

The canonical source for all of this is `fastlane/metadata/android/en-US/` — the
text below is a snapshot. Keep them in sync.

- **App name** (`title.txt`): `NetLens`
- **Short description** (`short_description.txt`, max 80 chars):
  > Network diagnostics toolkit: ping, traceroute, DNS, LAN scan, port scan & more
- **Full description** (`full_description.txt`): see the file — feature-grouped,
  no package references, ready as-is. From 1.8.0 it lists Connection Diagnosis and says its
  optional endpoint check contacts `www.google.com` only when the user runs it, matching the
  [privacy policy](PRIVACY_POLICY.md). Do not paste it into a listing for v1.7.0 or earlier.
- **What's new**: use the changelog for the versionCode you are uploading —
  `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`. Keep the note within
  [500 Unicode characters](https://support.google.com/googleplay/android-developer/answer/9859348).
  `supply` reads the versionCode from the AAB and picks the matching file automatically.

**Assets** (from `fastlane/metadata/android/en-US/images/`):
- App icon — `icon.png` (Play requires 512×512 PNG; verify dimensions)
- Feature graphic — `featureGraphic.png` (1024×500)
- Phone screenshots — `phoneScreenshots/*.png` (min 2, max 8)

**Console fields not stored in the repo** (fill manually):
- Category, tags, contact email/website, privacy policy URL
- Content rating questionnaire
- Data safety form
- Countries / pricing (free)

### Old listing (`com.ventoux.netlens`)
You can still edit the old app. Recommended: add a line to its description
pointing users to the renamed app, and/or unpublish once the new app is live.

---

## 2. fastlane supply (future releases)

> ⚠️ **Bootstrap limitation:** `supply` (the Play Developer API) **cannot create
> a new app, and cannot perform the first-ever upload** for a package. You must
> manually create `com.ventouxlabs.netlens` in the Play Console and upload one
> locally built gplay AAB by hand. Only
> *after* that can the automation below take over.

### Files in this repo
- `Gemfile` — declares `fastlane`. Run `bundle install` (commit `Gemfile.lock`).
- `fastlane/Appfile` — `package_name` + service-account key path (via
  `PLAY_SERVICE_ACCOUNT_JSON`).
- `fastlane/Fastfile` — two lanes:
  - `deploy` — upload the signed gplay AAB + listing to a track.
    Options: `track:` (internal/alpha/beta/production), `release_status:`
    (draft/completed), `aab:`.
  - `listing` — upload only the store listing (no binary).
- `.github/workflows/play-publish.yml` — reusable signed-AAB publisher invoked
  by tagged Release jobs for production, with manual dispatch retained for test
  tracks; it runs `fastlane deploy`.

### One-time service-account setup

> ✅ **Status (verified 2026-09-14):** the listing is bootstrapped, the
> `PLAY_SERVICE_ACCOUNT_JSON` secret is configured, and the **Play Publish** workflow
> successfully released versionCode 22 / v1.3.8 to production. Future `v*` tags
> automatically publish a completed production release after the signed Release job
> succeeds; no manual binary upload is needed.
>
> Listing inputs were verified ready on 2026-08-06: `title.txt`, `short_description.txt`
> (78/80 chars), `full_description.txt` (under 4000), `icon.png` 512×512,
> `featureGraphic.png` 1024×500, and four 1080×2160 phone screenshots. The data-safety
> answers below are pre-written, including the paste-ready IP-address justification.

1. Google Cloud Console → create a **service account**; create a JSON key.
2. Play Console → **Users & permissions** → invite the service-account email →
   grant release permissions for this app.
3. Add the JSON key as the **`PLAY_SERVICE_ACCOUNT_JSON`** GitHub repository
   secret (paste the whole file contents).

### Run it
- **Local:**
  ```bash
  bundle install
  PLAY_SERVICE_ACCOUNT_JSON=/path/to/key.json \
    bundle exec fastlane deploy track:internal release_status:draft
  ```
- **CI:** A version tag automatically publishes production after Release succeeds.
  Actions → **Play Publish** remains available for deliberate internal, alpha, or
  beta testing.

### Go-live checklist (completed 2026-09-14)

The following records the completed bootstrap. Play Publish run
[34804078212](https://github.com/bearyjd/netlens-android/actions/runs/34804078212)
uploaded versionCode 22 / v1.3.8 to production successfully.

**A. Bootstrap the listing** — Google's API cannot create the app or perform the
first upload for `com.ventouxlabs.netlens`:
- [x] Play Console → **Create app** → name `NetLens`, package `com.ventouxlabs.netlens`
- [x] Fill console-only fields: category, contact email, **privacy policy URL**
      (`https://github.com/bearyjd/netlens-android/blob/master/docs/PRIVACY_POLICY.md`
      — see `docs/PRIVACY_POLICY.md`), content rating questionnaire, data safety
      form (see "Data safety form answers" below), countries/pricing (free)
- [x] Manually upload the initial gplay AAB. Subsequent production uploads run through
      **Play Publish** (listing copy + assets remain in
      `fastlane/metadata/android/en-US/`).

### Capturing phone screenshots (proven 2026-08-06)

The shipped set is **1080x2160 (2:1), RGB with no alpha** — Play rejects alpha, and the
existing files set the ratio convention. Working recipe on the Pixel 9 Pro Fold:

```bash
D=4A111FDKD0000C; OUT=4619827677550801153   # OUTER display; the inner one captures black while folded
adb -s $D shell am start -a android.intent.action.VIEW -d "netlens://feature/<route>" -p com.ventouxlabs.netlens
sleep 2   # fire it TWICE - the first lands before nav is ready
adb -s $D shell am start -a android.intent.action.VIEW -d "netlens://feature/<route>" -p com.ventouxlabs.netlens
adb -s $D shell screencap -d $OUT -p > raw.png
```

Then crop with Pillow: `Image.open('raw.png').convert('RGB').crop((0,130,1080,130+2160))` —
`convert('RGB')` drops the alpha, and dropping the top 130px removes the status bar and lands
exactly on 2:1 with no padding.

Four things that cost time, so they are written down:

- **`screencap` needs an explicit `-d <displayId>`** on a foldable or it writes a warning into
  the PNG and corrupts it.
- **Crop the status bar; do not try to clean it.** SysUI demo mode
  (`settings put global sysui_demo_allowed 1`, then the `com.android.systemui.demo` broadcasts)
  does fix the clock, carrier, roaming and battery — but **persistent/ongoing notification icons
  survive it**, and those reveal which apps the device owner uses. Cropping removes the whole
  class of leak. Remember to `exit` demo mode and reset `sysui_demo_allowed` to 0 afterwards.
- **Confirm the destination before capturing.** Current builds accept `lanscan` (alias
  `scan`), `devices`, and `wifi`. Verify the screen title after navigation instead of
  assuming the intent opened the requested screen.
- **Populate the device first.** A wiped phone yields empty forms. The current `4_ping.png`
  shows a real ping to `8.8.8.8` with latency bars and summary stats; an empty Ping form is a
  strictly worse listing image. **Before capturing, set custom names on inventoried devices**
  (`Living Room TV`, `Office NAS`): the tagging feature hides real hostnames *and* makes the
  screenshots look curated rather than accidental.

**What not to show:** the Wi-Fi analyzer channel graph lists *neighbours'* SSIDs, which are
often surnames or flat numbers — third-party data you cannot rename. Use the Coverage tab
instead; it shows your own APs by short name, and survey exports omit full BSSIDs.

### Data safety review

Use the [privacy policy](PRIVACY_POLICY.md) as the network and storage inventory, and check
it against the candidate build and [Google Play's current disclosure guidance](https://support.google.com/googleplay/android-developer/answer/10787469).
These are review inputs, not prefilled Console answers:

- Verify what third-party IP lookups, DNS, WHOIS, and speed measurements send directly
  from the device. Scheduled widget traffic is not the same as a manual tool action.
- Distinguish results stored locally from user-initiated exports. Saved scans can contain
  optional coordinates. The new Connection Diagnosis report excludes Wi-Fi names and IP
  addresses, but its explicitly requested DNS/TLS check contacts Google and the resolver.
- Confirm Google Play Billing behavior from the Play flavor. The FOSS build has no Play Billing.
- Check the actual release and update disclosures before rollout; do not assume every
  network diagnostic is HTTPS or every provider processes data only ephemerally.

**B. Service account + the repository secret:**
- [x] Google Cloud Console → create a **service account** → create a **JSON key**
- [x] Play Console → **Users & permissions** → invite the service-account email →
      grant **release** permissions for this app
- [x] GitHub → repo **Settings → Secrets and variables → Actions** → add
      **`PLAY_SERVICE_ACCOUNT_JSON`** = the entire JSON key contents
      (the four `RELEASE_*` signing secrets are already set)

**C. First automated upload (historical):**
- [x] Before tag automation existed, Actions → **Play Publish** ran with
      `track: production`, `release_status: completed`
- [x] Confirm the run was fully green and the release appeared on the production track

### Notes
- The workflow reuses the existing release-signing secrets
  (`RELEASE_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`,
  `RELEASE_KEY_PASSWORD`) to build the signed AAB.
- `supply` reads the versionCode from the AAB; bump `gradle.properties` as usual.
- The workflows pin third-party actions by commit SHA; consult the workflow for the current revision.
