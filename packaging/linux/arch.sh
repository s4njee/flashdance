#!/bin/sh
# Makes the Arch package from the tarball, in a container of archlinux:base-devel:
#
#     docker run --rm -v "$PWD:/source:ro" -v <folder with the tarball>:/packages archlinux:base-devel \
#         /source/packaging/linux/arch.sh
set -eu
useradd --create-home maker
cp /source/packaging/linux/PKGBUILD /packages/flashdance-*-linux-x64.tar.gz /home/maker/
chown -R maker: /home/maker
cd /home/maker
# What it needs is for whoever runs it, not for packing.
su maker -c 'PKGEXT=.pkg.tar.zst makepkg --nodeps'
cp flashdance-*-x86_64.pkg.tar.zst /packages/
