# NetLens v1.9.0 release

The release is version code 29. The annotated tag `v1.9.0` points to commit
`80c97e75b14f4f5e2758a2b562fa9541a6f20442`. The maintainer approved the merge and the tag.

- The [Release run](https://github.com/bearyjd/netlens-android/actions/runs/51593533675) published the
  [GitHub release](https://github.com/bearyjd/netlens-android/releases/tag/v1.9.0) at 13:28 UTC. The
  downloaded APK is 1.9.0 (29), signed with the same certificate as 1.8.0
  (`8fdfc928f8f04c6fbca94d4712a599570b5262b71897f4f576f090aa086ae2b4`).
- Its files match a signed local build of the same code, except `META-INF/version-control-info.textproto`,
  which records the git commit. The local build ran in a git worktree, where it found no valid git data.
- The Play production upload finished at 13:40 UTC.
- F-Droid still suggested 1.7.0 (27) after publication.

Before the tag, the signed FOSS build updated 1.8.0 in place on an Android 13 emulator and kept its
History; Ping, Port Scanner and LAN Scan ran. The signed Play build was not run.

## Open

- **F-Droid:** 1.8.0 had not appeared yet, see the [1.8.0 handoff](release-v1.8.0-2026-12-23.md). Check
  that both versions build.
- **Android 17:** the blocked-access messages were checked on a Pixel 8 Pro with debug builds only. Open
  cases are in the [readiness notes](../backlog/android17-readiness-2026-12-22.md).
