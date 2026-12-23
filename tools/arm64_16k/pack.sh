#!/bin/bash
# Runs in the container. /w is the work folder, /t this folder (read-only).
set -euo pipefail
cd /w
[ -d sys/system ] || { mkdir -p sys; python3 -I /t/extract_super.py img/arm64-v8a/system.img parts; debugfs -R "rdump / sys" parts/system.img >/dev/null 2>&1; }
[ -d apexd ] || {
  python3 -I /t/extract_apexes.py sys/system/apex apeximg >/dev/null
  for i in apeximg/*.img; do
    n=apexd/$(basename "$i" .img); mkdir -p "$n"
    if file "$i" | grep -q EROFS; then fsck.erofs --extract="$n" --no-preserve --overwrite "$i"; else debugfs -R "rdump / $n" "$i"; fi >/dev/null 2>&1
  done
}
r=/tmp/r
mkdir -p $r/{bb,work,proc,sys,dev,data,apex,tmp,linkerconfig,system/framework} $r/deb/{usr/lib,usr/bin,proc,tmp}
ln -s usr/lib $r/deb/lib; ln -s usr/bin $r/deb/bin
for d in /debs/*.deb; do dpkg-deb --fsys-tarfile "$d" | tar -x --keep-directory-symlink -C $r/deb; done
cp $r/deb/usr/bin/busybox $r/bb/busybox
cp -a sys/system/{lib64,bin,etc} $r/system/; cp sys/system/framework/framework.jar $r/system/framework/
cp -a apexd/. $r/apex/; cp /t/init $r/init; cp guest/* $r/work/
chmod -R u+rwX,go+rX $r; chmod 755 $r/init $r/bb/busybox $r/apex/*/bin/*; chmod 444 $r/work/*
cd $r; find . | cpio -o -H newc --owner 0:0 2>/dev/null | gzip -1 > /w/initrd.gz
