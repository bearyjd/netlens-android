FROM docker.io/library/debian:trixie-slim
RUN dpkg --add-architecture arm64 && apt-get update -qq \
 && apt-get install -y -qq --no-install-recommends qemu-system-arm ipxe-qemu erofs-utils e2fsprogs cpio gzip file python3 unzip \
 && mkdir -p /debs && cd /debs \
 && apt-get download -qq busybox-static:arm64 iperf3:arm64 libiperf0:arm64 libc6:arm64 libc-bin:arm64 libssl3t64:arm64 \
    libsctp1:arm64 libgcc-s1:arm64 zlib1g:arm64 libzstd1:arm64
