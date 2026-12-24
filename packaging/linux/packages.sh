#!/bin/sh
# Makes the .deb and the .rpm from the tarball that `./gradlew :apps:desktop:linuxTarball` makes:
#
#     packaging/linux/packages.sh flashdance-0.1.0-linux-x64.tar.gz <folder for the packages>
#
# All of them, and the Arch package, hold what install.sh puts under /usr. It needs dpkg-deb and rpmbuild.
set -eu
here=$(cd "$(dirname "$0")" && pwd)
tarball=$(realpath "$1")
mkdir -p "$2"
out=$(realpath "$2")
name=$(basename "$tarball" .tar.gz)
version=${name#flashdance-}
version=${version%-linux-x64}
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
umask 022

tar -C "$work" -xzf "$tarball"
root=$work/deb
DESTDIR=$root "$work/$name/install.sh" /usr
mkdir -p "$root/DEBIAN" "$root/usr/share/doc/flashdance"
cp "$here/copyright" "$root/usr/share/doc/flashdance/copyright"
chmod -R u=rwX,go=rX "$root"
sed -e "s/@VERSION@/$version/" -e "s/@SIZE@/$(du -sk "$root/usr" | cut -f1)/" "$here/control" \
    > "$root/DEBIAN/control"
dpkg-deb --root-owner-group -Zxz --build "$root" "$out/$name.deb"

rpmbuild -bb --quiet --target x86_64 --define "_topdir $work/rpm" --define "_rpmdir $work/rpms" \
    --define "flashdance_version $version" --define "source_root $work/$name" \
    --define "copyright_file $here/copyright" "$here/flashdance.spec"
mv "$work"/rpms/x86_64/*.rpm "$out/$name.rpm"
