# NetLens v1.7.0 release

The release is version code 27. The annotated tag `v1.7.0` points to release commit `5f160a9e`.

- CI passed on `5f160a9e`.
- The user reported that the signed build on Tower and the phone checks worked, and confirmed the upload certificate (`8fdfc928f8f04c6fbca94d4712a599570b5262b71897f4f576f090aa086ae2b4`) before the tag was pushed. No command output or per-tool results were recorded.
- The Release run published the GitHub release at 15:59 UTC and the Play production job succeeded. Storefront availability was not verified. [Release run 47538883330](https://github.com/bearyjd/netlens-android/actions/runs/47538883330)
- F-Droid's package API still suggested 1.6.0 (code 26) after publication. The
  [F-Droid listing](https://f-droid.org/packages/com.ventouxlabs.netlens/) still showed it as suggested
  on December 7; GitHub and Play publication do not imply F-Droid availability.

## Open

- #236: not confirmed against RethinkDNS. Ask the reporter to try 1.7.0 once F-Droid offers it, and leave it open until they answer. Device rows are in [vpn-device-checklist-pr244.md](vpn-device-checklist-pr244.md).
- #237: check France under Play Console countries/regions.
