# libnetlensiperf.so license audit

Release gate 1 of [LAN throughput feasibility](superpowers/specs/2026-12-07-lan-throughput-feasibility.md).
Audited December 14 against iperf 3.22.1, the archive pinned by SHA-256 in `core/iperf/build.gradle.kts`,
built with NDK `27.1.12297006` for `arm64-v8a` and `x86_64`. This is an engineering record of the
notices found in the files, not legal advice.

## Result

- One notice was missing from the shipped asset: the NetBSD Foundation BSD notice inside
  `src/iperf_util.c`. `:core:iperf:generateIperfNotices` now copies it and fails if the block, its author's name or its
  redistribution clause can no longer be found. Other edits to the block pass, so re-audit on every
  iperf upgrade.
  The code under it (`getdelim` and `getline`) is preprocessed out while `iperf_config.h` defines
  `HAVE_GETLINE`, so neither symbol is in the built object. The notice ships anyway.
- The other third-party notices in iperf's files are in the upstream `LICENSE`, which ships verbatim,
  or in the `dscp.c` header, which was already appended.
- No file carries a copyleft license. OpenSSL authentication is off: `HAVE_SSL` is not defined, and
  OpenSSL is not linked.
- Two items are recorded below and left out of the asset. Both need an owner's decision if a stricter
  reading is wanted: the Jef Poskanzer credit in `timer.{c,h}` and the NDK startup object.

## iperf files

"LBNL" means the Regents of the University of California through Lawrence Berkeley National
Laboratory, under the BSD-style license at the top of iperf's `LICENSE`. "Asset" is
`open_source_notices_iperf.txt`; "LICENSE" is the part of it copied verbatim from upstream.

| File (under `src/`) | Built as | Copyright and license in the file | Where the notice ships |
| --- | --- | --- | --- |
| `cjson.c` | source | Dave Gamble and cJSON contributors 2009-2017, MIT | LICENSE |
| `cjson.h` | header | Dave Gamble and cJSON contributors 2009-2017, MIT | LICENSE |
| `dscp.c` | source | Markus Friedl 2000, Damien Miller 2005-2006, BSD 2-clause (from OpenSSH) | Asset, appended `dscp.c` header |
| `flowlabel.h` | header | LBNL 2014. Says it holds a stripped copy of Linux `linux/in6.h`; that struct and its flags are in a branch for kernels before 3.7, which the NDK headers skip | LICENSE |
| `iperf.h` | header | LBNL 2014-2020, 2023 | LICENSE |
| `iperf_api.c` | source | LBNL 2014-2026 | LICENSE |
| `iperf_api.h` | header | LBNL 2014-2025 | LICENSE |
| `iperf_auth.c` | source | LBNL 2014-2026. The OpenSSL code is preprocessed out | LICENSE |
| `iperf_client_api.c` | source | LBNL 2014-2023 | LICENSE |
| `iperf_error.c` | source | LBNL 2014-2022 | LICENSE |
| `iperf_locale.c` | source | LBNL 2014-2022; based on code by the Board of Trustees of the University of Illinois 1999-2003 (NCSA license) | LICENSE, whose Illinois notice is listed under `units.{c,h}` with the same holder, years and terms |
| `iperf_locale.h` | header | LBNL 2014-2020 | LICENSE |
| `iperf_pthread.c` | source | No header. Covered by the project `LICENSE` | LICENSE |
| `iperf_pthread.h` | header | No header. Covered by the project `LICENSE` | LICENSE |
| `iperf_sctp.c` | source | LBNL 2014-2019 | LICENSE |
| `iperf_sctp.h` | header | LBNL 2014 | LICENSE |
| `iperf_server_api.c` | source | LBNL 2014-2023 | LICENSE |
| `iperf_tcp.c` | source | LBNL 2014-2022 | LICENSE |
| `iperf_tcp.h` | header | LBNL 2014 | LICENSE |
| `iperf_time.c` | source | LBNL 2014-2018 | LICENSE |
| `iperf_time.h` | header | LBNL 2014-2018 | LICENSE |
| `iperf_udp.c` | source | LBNL 2014-2026 | LICENSE |
| `iperf_udp.h` | header | LBNL 2014 | LICENSE |
| `iperf_util.c` | source | LBNL 2014-2026; NetBSD Foundation 2011, BSD 2-clause (contributed by Christos Zoulas) | LICENSE, and the asset's appended NetBSD notice |
| `iperf_util.h` | header | LBNL 2014-2017 | LICENSE |
| `net.c` | patched copy | LBNL 2014-2023; Eric Jackson 2001, BSD 3-clause; from libtask, Russ Cox 2005-2007, MIT, with Lucent Technologies 2003 | LICENSE |
| `net.h` | header, original and patched copy | LBNL 2014, 2017 | LICENSE |
| `portable_endian.h` | header | Public domain, Mathias Panzenböck | LICENSE (no notice required) |
| `queue.h` | header | Regents of the University of California 1991, 1993, BSD 3-clause (OpenBSD, NetBSD) | LICENSE |
| `tcp_info.c` | source | LBNL 2014, 2017 | LICENSE |
| `timer.c` | source | LBNL 2014. "Based on timers.c by Jef Poskanzer. Used with permission." | LICENSE. The credit carries no license text and is not added |
| `timer.h` | header | LBNL 2014, with the same credit for `timers.h` | LICENSE. As above |
| `units.c` | source | University of Illinois 1999-2003 (NCSA license) | LICENSE |
| `units.h` | header | LBNL 2014 | LICENSE |
| `version.h.in` | generates `version.h` | LBNL 2014 | LICENSE |

## NetLens files

Under `core/iperf/src/main/cpp/`, part of NetLens and covered by the repository `LICENSE`.

| File | Note |
| --- | --- |
| `bridge.c` | JNI bridge written for NetLens. |
| `iperf_config.h` | Output of iperf's `./configure`, run once and checked in. The file has no copyright or license text from the generator. |
| `CMakeLists.txt` | Not compiled in; it applies the socket hook to `net.c` and `net.h`. |

## Android NDK

These come from the toolchain, not from iperf, and are not in the iperf asset.

| Input | What reaches the library | Notice position |
| --- | --- | --- |
| Bionic and Linux UAPI headers, and Clang's own headers | Declarations, constants, macros and inline functions | Not reproduced |
| `crtbegin_so.o`, `crtend_so.o` | Android's shared-library startup objects | Not reproduced. The NDK's `NOTICE` files carry Android Open Source Project notices; which of them covers these objects was not traced |
| `libclang_rt.builtins` (`arm64-v8a` only) | Two object files: `outline_atomic_ldadd8_4.S.o` (an outlined atomic) and `aarch64.c.o` (CPU feature detection, including its startup constructor) | Apache 2.0 with LLVM exceptions, per the NDK's `NOTICE.toolchain`; the exceptions waive the notice requirement for compiled output |
| `libc`, `libm`, `libdl`, `liblog`, `libandroid` | Linked dynamically; no code copied | None |

## Repeating the audit

Do this when the pinned version, `IPERF_SOURCES`, `iperf_config.h` or the ABI list changes. After
`./gradlew :core:iperf:assembleRelease`, in each `core/iperf/.cxx/RelWithDebInfo/*/<abi>/`:

- `ninja -t deps` lists every source and header each object was built from.
- Add `-Wl,--trace` to the link command from `ninja -t commands` to list the linked objects.

Then search those iperf files for `Copyright`, `Based on`, `adopted`, `adapted`, `lifted` and
`public domain`, reading past the file header: the NetBSD notice is in the middle of `iperf_util.c`.
