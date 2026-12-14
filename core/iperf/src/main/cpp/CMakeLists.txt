# Builds ESnet iperf 3.22.1 (put into IPERF_SRC_DIR by Gradle, see build.gradle.kts) together
# with the NetLens JNI bridge as one shared library. Two small insertions are applied to net.c and
# net.h at configure time: a socket hook that lets NetLens route each client socket to one Network.
# Each insertion must match its anchor exactly once or configuration fails, so an upstream change
# can never silently drop the routing hook.
cmake_minimum_required(VERSION 3.22.1)
project(netlens_iperf C)

set(IPERF_SRC_DIR "" CACHE PATH "Extracted iperf source tree (the directory containing src/)")
set(IPERF_VERSION "" CACHE STRING "Pinned iperf version, passed by Gradle")
if(NOT EXISTS "${IPERF_SRC_DIR}/src/iperf_api.c")
    message(FATAL_ERROR "IPERF_SRC_DIR must point at an extracted iperf source tree: '${IPERF_SRC_DIR}'")
endif()

function(replace_once content_var anchor replacement)
    set(content "${${content_var}}")
    string(FIND "${content}" "${anchor}" first)
    if(first EQUAL -1)
        message(FATAL_ERROR "iperf patch anchor not found; upstream changed:\n${anchor}")
    endif()
    string(LENGTH "${anchor}" anchor_len)
    math(EXPR after "${first} + ${anchor_len}")
    string(SUBSTRING "${content}" ${after} -1 rest)
    string(FIND "${rest}" "${anchor}" again)
    if(NOT again EQUAL -1)
        message(FATAL_ERROR "iperf patch anchor matched more than once:\n${anchor}")
    endif()
    string(REPLACE "${anchor}" "${replacement}" content "${content}")
    set(${content_var} "${content}" PARENT_SCOPE)
endfunction()

set(PATCHED_DIR "${CMAKE_BINARY_DIR}/patched")
# These are read at configure time only, so a changed source tree must force a new configure.
set_property(DIRECTORY APPEND PROPERTY CMAKE_CONFIGURE_DEPENDS
    "${IPERF_SRC_DIR}/src/net.c" "${IPERF_SRC_DIR}/src/net.h" "${IPERF_SRC_DIR}/src/version.h.in")
file(READ "${IPERF_SRC_DIR}/src/net.c" NET_C)
file(READ "${IPERF_SRC_DIR}/src/net.h" NET_H)

replace_once(NET_C "/* create a socket */\nint\ncreate_socket("
"/* NetLens: hook called with each new client socket; a nonzero return aborts the socket. */\nint (*iperf_socket_hook)(int fd) = NULL;\n\n/* create a socket */\nint\ncreate_socket(")

replace_once(NET_C "    if (bind_dev) {\n        if (bind_to_device(s, domain, bind_dev) < 0) {\n            saved_errno = errno;\n            close(s);\n            freeaddrinfo(local_res);"
"    if (iperf_socket_hook != NULL && iperf_socket_hook(s) != 0) {\n        saved_errno = errno ? errno : EPERM;\n        close(s);\n        if (local)\n            freeaddrinfo(local_res);\n        freeaddrinfo(server_res);\n        errno = saved_errno;\n        return -1;\n    }\n\n    if (bind_dev) {\n        if (bind_to_device(s, domain, bind_dev) < 0) {\n            saved_errno = errno;\n            close(s);\n            freeaddrinfo(local_res);")

replace_once(NET_H "#endif /* __NET_H */" "extern int (*iperf_socket_hook)(int fd);\n\n#endif /* __NET_H */")

# version.h is normally produced by ./configure from version.h.in; do the same substitution here.
file(READ "${IPERF_SRC_DIR}/src/version.h.in" VERSION_H)
string(REPLACE "@PACKAGE_VERSION@" "${IPERF_VERSION}" VERSION_H "${VERSION_H}")
if(NOT VERSION_H MATCHES "IPERF_VERSION \"${IPERF_VERSION}\"")
    message(FATAL_ERROR "version.h.in did not produce IPERF_VERSION ${IPERF_VERSION}")
endif()
file(WRITE "${PATCHED_DIR}/version.h" "${VERSION_H}")

file(WRITE "${PATCHED_DIR}/net.c" "${NET_C}")
file(WRITE "${PATCHED_DIR}/net.h" "${NET_H}")

set(IPERF_SOURCES
    cjson.c dscp.c iperf_api.c iperf_auth.c iperf_client_api.c iperf_error.c iperf_locale.c
    iperf_pthread.c iperf_sctp.c iperf_server_api.c iperf_tcp.c iperf_time.c iperf_udp.c
    iperf_util.c tcp_info.c timer.c units.c)
list(TRANSFORM IPERF_SOURCES PREPEND "${IPERF_SRC_DIR}/src/")

add_library(netlensiperf SHARED ${IPERF_SOURCES} "${PATCHED_DIR}/net.c" bridge.c)
target_include_directories(netlensiperf PRIVATE "${PATCHED_DIR}" "${IPERF_SRC_DIR}/src" "${CMAKE_CURRENT_SOURCE_DIR}")
target_compile_definitions(netlensiperf PRIVATE HAVE_CONFIG_H _GNU_SOURCE)
target_compile_options(netlensiperf PRIVATE -O2 -fPIC)
# Reproducible builds: the library must not depend on where the checkout is, or F-Droid cannot match the
# released APK. Map the source and build paths out of the debug info, and drop the build ID, which the
# linker would otherwise hash from that debug info before it is stripped.
target_compile_options(netlensiperf PRIVATE
    "-ffile-prefix-map=${IPERF_SRC_DIR}=iperf"
    "-ffile-prefix-map=${CMAKE_CURRENT_SOURCE_DIR}=netlens"
    "-ffile-prefix-map=${CMAKE_BINARY_DIR}=build")
target_link_options(netlensiperf PRIVATE -Wl,--build-id=none)
# 16 KB page-size compatibility for NDK r27 and lower.
target_link_options(netlensiperf PRIVATE -Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384)
target_link_libraries(netlensiperf PRIVATE android log m)
