# NetLens v1.6.0 release

The release is version code 26. The annotated tag `v1.6.0` points to release commit `1f6c6a93`. The version bump, changelog, and Fastlane notes are in that commit.

- The FOSS, Google Play, and unflavored unit-test tasks passed on Tower in the `dev` Distrobox. Both release APKs passed `apksigner verify`, and both AABs passed `jarsigner -verify` with certificate-chain and streaming-verification warnings.
- The Google Play APK's upload certificate SHA-256 was `8fdfc928f8f04c6fbca94d4712a599570b5262b71897f4f576f090aa086ae2b4`, matching the previously confirmed upload certificate. The user confirmed the match before the tag was pushed.
- GitHub published the release at 03:53 UTC with `app-foss-release.apk` as its sole attached asset. [GitHub release](https://github.com/bearyjd/netlens-android/releases/tag/v1.6.0)
- The Play production job completed successfully at 03:59 UTC for version code 26. Storefront availability was not independently verified. [Release run 46104454432](https://github.com/bearyjd/netlens-android/actions/runs/46104454432)
- F-Droid's package API confirmed NetLens is listed and reported v1.5.1 (code 25) as the suggested version at release time. [F-Droid package API](https://f-droid.org/api/v1/packages/com.ventouxlabs.netlens)
