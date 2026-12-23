# F-Droid merge request for NetLens 1.8.0

**Submitted on December 23, 2026** as [fdroiddata !63827](https://gitlab.com/fdroid/fdroiddata/-/merge_requests/63827), from the
maintainer's fork, and merged the same day. The merge request there is the current text; this page keeps the background.
All nine jobs of its pipeline passed, including `fdroid build` and `check apk`.

A test build of the recipe in F-Droid's `buildserver-trixie` image, with steps modelled on their CI
job and limited to 4 CPUs and 16 GB, succeeded on the same day. F-Droid's tool compared it with the
published FOSS APK and accepted it. With 22 CPUs visible, the build ran out of Kotlin compiler heap:
the Kotlin daemon inherits the 2 GB in `org.gradle.jvmargs`. If F-Droid's builder hits that, add
`kotlin.daemon.jvmargs=-Xmx4g` to `gradle.properties` in `prebuild` (not tested).

## Why it is needed, and when

1.8.0 is the first release with native code that NetLens compiles itself (`core:iperf`). The recipe's
`AutoUpdateMode` copies the previous build entry for a new tag, and that entry declares no NDK and
no iperf source, so the automatic 1.8.0 build would fail: F-Droid has no NDK installed for it and
does not allow the build to download the iperf tarball.

The tag was pushed and the merge request submitted on December 23, 2026.

## Steps before submitting (done)

1. Done: [`fdroid/com.ventouxlabs.netlens.yml`](../fdroid/com.ventouxlabs.netlens.yml) names the tag
   commit, `83de12fb39399e40a1f9254f774c34048c7a5ddc` (`git rev-list -n 1 v1.8.0`).
2. In fdroiddata, add `srclibs/iperf.yml`:

   ```yaml
   RepoType: git
   Repo: https://github.com/esnet/iperf.git
   ```

3. Copy the 1.8.0 build entry and the two `CurrentVersion` lines into
   `metadata/com.ventouxlabs.netlens.yml`. Do not copy the comment at the top of the mirror.
4. Run `fdroid lint com.ventouxlabs.netlens` and, if a buildserver is available,
   `fdroid build com.ventouxlabs.netlens:28`.

## Merge request title

NetLens: build 1.8.0 (28) with NDK r27b and the iperf srclib

## Merge request description

NetLens 1.8.0 adds a LAN throughput test built on ESnet iperf 3.22.1 (BSD-style licenses; its
notices ship in the app under Settings > About). The app compiles iperf from source with a small JNI
bridge, so this version needs two things the earlier entries did not:

- `ndk: r27b` (the project pins NDK 27.1.12297006).
- A new `iperf` srclib, pinned to commit `acc0ed500fb2c421999948a72bb6a9e05af528d8` (tag `3.22.1`).
  The recipe passes it to Gradle as `iperf.srcDir`, so the build does not download anything itself.
  Without that property the Gradle build fetches the release tarball and checks its SHA-256. The
  tag's tree matches that tarball apart from `.gitignore`.

The app applies two small insertions to iperf's `net.c` and `net.h` at CMake configure time (a socket
hook). Configuration fails if an insertion does not match exactly once. Only `arm64-v8a` and `x86_64`
are built.

`Binaries:` and `AllowedAPKSigningKeys` are unchanged.

## Things to watch in the F-Droid build log

- CMake 3.22.1 must be available to the build. If the buildserver does not install it by itself, add
  `sudo: sdkmanager "cmake;3.22.1"` to the build entry.
- The iperf source contains test key files (`src/private.pem`, `src/public.pem`) that are not
  compiled or packaged. If the scanner objects, add them to `scandelete`.

## Reproducibility

Checked on December 14, 2026 with unsigned `assembleFossRelease` builds, `--no-build-cache`, on one
Linux host:

- Two clean builds of the same checkout were byte-identical before any change.
- A build from a second path was not: `libnetlensiperf.so` differed on both ABIs, because the source
  paths reached its debug info and from there its build ID. CMake now maps those paths out and links
  with no build ID.
- After that change, the checkout and a fresh clone at a different path, the clone taking iperf from a
  git checkout through `iperf.srcDir`, produced byte-identical APKs.

A git worktree is not a valid comparison: the Android Gradle plugin cannot read its `.git` file, so
`META-INF/version-control-info.textproto` differs.

`:app` now pins the same NDK as `core:iperf`. It strips the merged native libraries, and without the
pin it looks for the plugin's default NDK, which F-Droid would not have installed.

The December 23 container build (see the top) also matched the published, signed APK. **Not checked:**
F-Droid's production buildserver.
