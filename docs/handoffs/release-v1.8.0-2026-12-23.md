# NetLens v1.8.0 release

The release is version code 28. The annotated tag `v1.8.0` points to commit
`83de12fb39399e40a1f9254f774c34048c7a5ddc`.

- CI passed on `83de12fb` before the tag was pushed.
- The maintainer confirmed the signing certificate
  (`8fdfc928f8f04c6fbca94d4712a599570b5262b71897f4f576f090aa086ae2b4`) and the Play Data safety check,
  and approved the tag.
- The signed local build was made at `f5c25ded`. Only documentation and store images changed between
  that commit and the tag.
- The [Release run](https://github.com/bearyjd/netlens-android/actions/runs/51362110938) published the
  [GitHub release](https://github.com/bearyjd/netlens-android/releases/tag/v1.8.0) at 15:15 UTC. The
  downloaded APK is 1.8.0 (28) and carries the certificate above.
- The Play production job failed on its first attempt, before any upload: Maven Central answered the
  Gradle build with HTTP 429 (too many requests). Rerunning only that job
  (`gh run rerun <run id> --failed`) succeeded at 15:38 UTC. The public store page showed
  1.8.0 later the same day.
- F-Droid still suggested 1.7.0 (27) after publication.

## Open

- **F-Droid:** [fdroiddata !63827](https://gitlab.com/fdroid/fdroiddata/-/merge_requests/63827) was
  merged on December 23 at 18:14 UTC ([background](../fdroid-mr-1.8.0.md)). A container test build matched the published
  FOSS APK. F-Droid still
  offered 1.7.0 later that day: check the [listing](https://f-droid.org/packages/com.ventouxlabs.netlens/),
  and look for a failed build if it has not changed by about December 30.
- **Phone checks:** most checks ran on debug builds on a Pixel 8 Pro. What was not tried is listed in the
  [review handoff](unreleased-review-2026-12-07.md) and the [changelog](../../CHANGELOG.md).
- **After 1.8.0, tried on a Pixel 8 Pro on December 24 (debug build, Android 17):** the channel graph
  matches the crowding card on 2.4, 5 and 6 GHz, including 160 MHz networks, and its axis labels stay
  readable at 200% text. The Wake-on-LAN target window saves, cancels and rejects bad input as
  intended. The keyboard could cover its buttons; #387 fixes that on Android 12 and later, and on
  Android 10 and 11 the keyboard must be closed first. Not tried: older Android versions, landscape, 5 GHz channels 169 to 177, 80+80 and 320 MHz networks, sending to a real
  computer, TalkBack.
- **Baseline profile:** refreshed after this release (#384), so 1.8.0 itself carries the November 26 one.
