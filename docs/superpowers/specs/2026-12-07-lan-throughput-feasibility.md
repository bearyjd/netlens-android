# LAN throughput feasibility

Status: source build demonstrated; Android runtime and release packaging not yet verified.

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

No third-party source or binaries were added to NetLens. No app was installed or network
throughput test run.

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
2. Pin the NDK and source for CI and FOSS builds. Verify both APK alignment and actual loading on
   a 16 KB device, and verify the complete APK against a clean [F-Droid-style build](https://f-droid.org/docs/Reproducible_Builds/).
   Confirm the supported ABI list before adding a required native dependency.
3. Test upload, reverse download, refused connections, a stalled or busy server, cancellation,
   and a changed network. Include blocked local access and recovery in the
   [Android local-network permission](https://developer.android.com/privacy-and-security/local-network-permission)
   matrix, especially before a future target-SDK upgrade. Do not add a new manifest permission
   as part of the source-build spike.
