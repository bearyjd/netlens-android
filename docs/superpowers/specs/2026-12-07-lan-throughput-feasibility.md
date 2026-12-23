# LAN throughput feasibility

Status: routing and cancellation demonstrated on phones, and a screen drives the engine and saves completed runs to History; release packaging is not finished; 16 KB alignment passes static checks and the x86_64 library loads under 16 KB page-size emulation (4 KB kernel); the arm64-v8a library loads and runs on a 16 KB arm64 kernel in QEMU, not yet on a phone with 16 KB pages.

## Recommendation

Prototype a narrow client around source-built `libiperf`. It speaks to an existing iPerf3 server
the user runs. Do not ship a prebuilt executable or start by reimplementing the wire protocol.
ESnet documents [the iPerf3 client and reverse test](https://software.es.net/iperf/invoking.html)
but [does not officially support Android](https://software.es.net/iperf/obtaining.html).

| Option | Tradeoff |
| --- | --- |
| Pinned ESnet source plus a small Android bridge | Reuses iPerf3 interoperability, but we own the Android build, cancellation, socket routing, and updates. Recommended for the spike. |
| Bundle a third-party Android binary | Useful as a reference, not a release dependency. It introduces executable packaging and provenance questions before solving cancellation or per-socket routing. |
| Reimplement the iPerf3 client in Kotlin | Avoids the NDK but makes NetLens responsible for protocol compatibility, behavior against older servers, and hostile peer input. Not the first attempt. |
| Reuse Internet Speed Test against a local HTTP server | A different protocol and server setup. It would not interoperate with an existing iPerf3 server. |

## What the spike verified

- Downloaded [ESnet's iPerf3 3.22.1 release archive](https://downloads.es.net/pub/iperf/) and verified
  the published SHA-256: `de018b5252e2a7068c89fac8b35a295d83334f2b7814aa9532a2a8107b04a4a9`.
- Built `libiperf.so` for Android API 29 on `arm64-v8a` and `x86_64` with NDK
  `27.1.12297006`, using `--without-openssl --disable-static`. Dynamic dependencies were only
  Android's `libc.so`, `libdl.so` and `libm.so`; the OpenSSL feature was absent.
- Used the two linker flags in [Android's NDK r27 page-size guidance](https://developer.android.com/guide/practices/page-sizes#compile-r27-lower).
  All loadable segments reported `0x4000` alignment. This checks the ELF files, not APK packaging
  or loading on a 16 KB device.
- Rebuilt both ABIs from a fresh extraction in a different directory on the same host. After
  `llvm-strip --strip-debug`, each library matched its first build byte for byte. This is not a
  cross-host or full-APK reproducibility check.

No third-party source or binaries were added to NetLens. The runtime spike below used a
throwaway harness app outside this repository.

## Runtime spike results

Run on a Pixel 8 Pro (arm64) against a host `iperf3 -s` on the same 192.168.1.0/24 Wi-Fi, using
the arm64 `libiperf.so` above plus a ~30-line patch to `create_socket()` in `net.c` that calls a
hook on every new client socket before bind or connect. The hook applied
`android_setsocknetwork` to that socket only, never the process. A small JNI bridge ran one
client test and exposed cancel, which called `shutdown(fd, SHUT_RDWR)` on the registered sockets.

| Case | Result |
| --- | --- |
| Upload and reverse download, VPN off | Completed, about 120-270 Mbps. Hook ran twice (control and data socket). The server saw the phone's Wi-Fi address. |
| VPN on (Tailscale advertising the LAN subnet), policy refuses | Refused before any socket. |
| VPN on, bind to Wi-Fi anyway | `android_setsocknetwork` failed with EPERM; the hook aborted the socket and nothing was sent. The OS refuses to bind past a non-bypassable VPN, so this fails closed. |
| VPN on, no per-socket binding | Connected, but through the tunnel: the server saw the subnet router (192.168.1.5), not the phone. This is the silent mis-route the refuse-on-VPN rule prevents. |
| Cancel during upload or download | Returned 2-35 ms after the cancel call. |
| Cancel with the server process stopped (accepts, never answers) | Returned 5 ms after cancel. |
| Cancel while connecting to an unanswered address | Run ended at the 800 ms cancel point (cancel at 800 ms, run took 805 ms), with a 20 s connect timeout set. |
| Wi-Fi turned off mid-transfer | libiperf failed on its own 1.3 s later; no cancel needed. |
| Refused port, unreachable host | Clean errors in 25 ms and 2.3 s. |
| Public, off-subnet and hostname targets | Refused by the app-side policy before any socket. |

**Finding: libiperf leaks one socket per cancelled or failed run.** It closes stream and control
sockets only in `iperf_client_end`, which the error and cancel paths skip, and
`iperf_free_test` does not close them. Open sockets grew 11 to 16 over five cancels. The fix is
to record each socket's inode in the hook and, after the run, close any registered fd that is
still the same socket. With that sweep the count stayed flat (9) across five cancels and a
full run, and a normal run swept 0. A real bridge must do this and must not rely on
`iperf_free_test`.

Not covered by the harness: app backgrounding and process death, a 16 KB-page device or APK packaging, the
x86_64 emulator, IPv6, and more than one Wi-Fi network. A server that accepts then stalls was
simulated with SIGSTOP, not a real busy server.

### Through the app (Pixel 10 Pro Fold, Android 17, targetSdk 35)

A debug build with the `LAN Throughput` screen, installed under a throwaway application ID,
ran against the same host server. With Tailscale on, Start was refused with the VPN message and
the server saw no connection. With it off, upload reached 171 Mbps and download 321 Mbps, and the
server saw the Fold's Wi-Fi address. Cancel returned to Start and closed the server's connection;
the process's open socket count did not grow over four cancels. Pressing Home during a 30 s run
dropped both server connections within 3 s and the app showed "cancelled" on return. No
local-network permission prompt appeared and no manifest permission was added, at target SDK 35;
re-run this before raising the target SDK. Not yet tried through the app: Wi-Fi loss, a
32-bit device (the screen shows an unsupported message there), and a 16 KB-page device.

### Unattended device checks, December 14

Built from `47f3af74` (master, 1.8.0).

**16 KB page size: static checks passed, loading not verified.** `zipalign -c -P 16 -v 4`
(build-tools 36.0.0) succeeded on the unsigned FOSS release APK and on the FOSS and GPlay debug
APKs. `llvm-readelf -lW` (NDK `27.1.12297006`) reported `0x4000` alignment for every `LOAD` segment
of every native library in those three APKs, including `libnetlensiperf.so` for `arm64-v8a` and
`x86_64`. The signed release APK and the GPlay release APK were not checked.

The load check was not run:

- The local SDK has no emulator and no system image, and nothing was downloaded. The note in
  `.github/workflows/baseline-profile.yml` also says this machine's kernel segfaults the emulator;
  that was not re-tested.
- No phone accepted an ADB connection, so none could be asked for `getconf PAGE_SIZE`. Only a
  device that reports `16384` can run this check. No developer option was changed.

**Wi-Fi loss through the app: not run.** Both phones that wireless ADB advertised during the
session answered ping but refused the connection on port 5555. No package was installed, no phone
setting was changed, and no `iperf3` server was started. The Wi-Fi loss result in the runtime spike
table comes from the throwaway harness, not from the app.

To finish it, turn wireless ADB back on (`adb tcpip 5555` over USB) with the phone unlocked, run an
`iperf3` server on the same subnet (this host has none on its `PATH`), start a run in the app, and
cycle Wi-Fi with one detached on-device command so it always comes back:
`adb shell "nohup sh -c 'sleep 3; svc wifi disable; sleep 15; svc wifi enable' >/dev/null 2>&1 &"`.
Expect the run to end with an error, no row in History, and a later run to work.

### 16 KB page-size load on an emulator, December 14

**The x86_64 library loads under 16 KB page-size emulation (4 KB kernel).** The
`16 KB page-size load` workflow
([first run](https://github.com/bearyjd/netlens-android/actions/runs/49285093252), commit
`48fa8f40`, [PR #292](https://github.com/bearyjd/netlens-android/pull/292)) booted
`system-images;android-35;google_apis_ps16k;x86_64` on a GitHub runner. `getconf PAGE_SIZE` reported
`16384`, and `NativeIperfLoadTest` passed: `System.loadLibrary` succeeded on
`base.apk!/lib/x86_64/libnetlensiperf.so` and one JNI call returned. API 35 was chosen because
Android 16 added a compatibility mode that can run 4 KB-aligned libraries on a 16 KB kernel.

The 16 KB pages are emulated. In Google's x86_64 16 KB images
[the kernel runs in 4 KB mode](https://android-developers.googleblog.com/2024/08/adding-16-kb-page-size-to-android.html)
and only the addresses exposed to applications are 16 KB aligned, so `16384` is the userspace page
size and does not show a 16 KB kernel.

This covers a debug instrumented-test APK of `core:iperf` only. Not verified: the `arm64-v8a`
library, a 16 KB kernel, any phone with 16 KB pages, loading from the signed or release app APK, and
a throughput run with 16 KB pages. The workflow runs again on pull requests that touch
`core/iperf/`.

### 16 KB arm64 load, December 23

**The arm64-v8a libraries of the published 1.8.0 release load and run on a real 16 KB kernel.** This
was the APK from the GitHub release (SHA-256 `8d16b4d3…98475e`), signed with the release key. It was
not a phone: QEMU emulated the CPU and booted the 16 KB kernel from Google's Android 15 arm64 image
(`arm64-v8a-ps16k-35_r05.zip`), and Android's own linker and runtime (`dalvikvm`) loaded the
libraries straight from the APK. Android 15 has no compatibility mode that could hide a bad build.

- Every `LOAD` segment of its three arm64 libraries is aligned to 16 KB, and `zipalign -P 16` passes.
- `libnetlensiperf.so`, `libandroidx.graphics.path.so` and `libdatastore_shared_counter.so` load. Only
  iperf's own code is then run.
- A 3-second iperf run to a server in the same machine finishes in each direction, and cancel stops a
  60-second run after 3 seconds with no socket left open.
- A control library linked the default way for 4 KB pages fails to load, and the same code linked for
  16 KB loads. Some other 4 KB layouts do load and crash later, so the script checks the alignment of
  every library as well.

Not covered: a full Android boot, the app's screens, binding a socket to a Wi-Fi network, the APK that
Google Play builds for a phone, and a real 16 KB phone. To repeat it after a change to the NDK, iperf
or packaging (about two minutes after the 1.8 GB image download, with Podman, a JDK, the SDK and an NDK):
`tools/arm64_16k/run.sh <foss release apk> <work folder>`.

## First client scope

- Foreground only: one explicit Start for a user-controlled LAN server, one TCP stream, a short
  capped duration, and one direction per run. Upload is client-to-server; download uses iPerf3
  reverse mode. No public servers, UDP, background retries, arbitrary flags, or deep-link starts.
- Start with a numeric IPv4 address on the directly connected private Wi-Fi or Ethernet subnet
  and a validated port. Reject broadcast, multicast, loopback and non-LAN targets. If the
  app's current default route is a VPN or the LAN cannot be confirmed, stop with an explanation.
  The native control and data sockets must use the same approved network; never retry another
  interface or change the whole app's network binding.
- Cancel must stop the actual traffic and release the native session, including while waiting
  for a server or a stalled stream. Prove this on an emulator and phone before adding the screen.
  Review the behavior on app backgrounding and network loss. Use a small typed bridge, not raw
  command-line arguments or arbitrary JSON returned to the UI.
- Measure throughput, not latency. After transport validation, add successful completed runs
  to separate History storage with direction and duration; do not write cancelled or failed
  results as zero-speed Internet Speed Test entries.

## Release gates

1. Audit every compiled file against the pinned [upstream license and notices](https://raw.githubusercontent.com/esnet/iperf/3.22.1/LICENSE)
   and retain all applicable notices in source and binary distributions. Disable OpenSSL-based
   authentication for the first slice; the test is only for a server the user controls on a trusted LAN.
   The per-file record is [the iperf license audit](../../iperf-license-audit.md).
2. Pin the NDK and source for CI and FOSS builds. Verify both APK alignment and actual loading on
   a 16 KB device, and verify the complete APK against a clean [F-Droid-style build](https://f-droid.org/docs/Reproducible_Builds/).
   Confirm the supported ABI list before adding a required native dependency.
3. Test upload, reverse download, refused connections, a stalled or busy server, cancellation,
   and a changed network. Include blocked local access and recovery in the
   [Android local-network permission](https://developer.android.com/privacy-and-security/local-network-permission)
   matrix, especially before a future target-SDK upgrade. Do not add a new manifest permission
   as part of the source-build spike.

## Full-APK reproducibility, December 14

Unsigned FOSS release APKs built on one host from two paths are byte-identical, including one that
takes the iperf source from `-Piperf.srcDir`. This needed CMake path mapping, no native build ID and
the pinned NDK on `:app`. Cross-host and F-Droid buildserver reproducibility are still unverified;
see the [F-Droid merge request draft](../../fdroid-mr-1.8.0.md#reproducibility).
