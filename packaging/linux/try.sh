#!/bin/sh
# Installs a package in a fresh container of a system it is for, and tries it there:
#
#     docker run --rm -v "$PWD:/source:ro" -v <folder>:/packages:ro debian:stable-slim \
#         /source/packaging/linux/try.sh /packages/flashdance-0.1.0-linux-x64.deb
#
# Only the package says what Flashdance needs. What is added here is a display, Python and a font.
set -eu
package=$1
version=$(basename "$package" | cut -d- -f2)
again() { "$@" || { sleep 20; "$@"; } || { sleep 60; "$@"; }; }
case $package in
*.deb)
    export DEBIAN_FRONTEND=noninteractive
    again apt-get -q update
    again apt-get -q install -y --no-install-recommends "$package"
    again apt-get -q install -y --no-install-recommends xvfb xauth python3 fonts-dejavu-core
    remove='apt-get -q remove -y flashdance'
    ;;
*.rpm)
    # Whatever weak dependencies there are would hide a missing one.
    again dnf -q install -y --setopt=install_weak_deps=False "$package"
    again dnf -q install -y --setopt=install_weak_deps=False xorg-x11-server-Xvfb xorg-x11-xauth python3 \
        dejavu-sans-fonts
    remove='dnf -q remove -y flashdance'
    ;;
*.pkg.tar.zst)
    version=${version%-*}
    again pacman -Syu --noconfirm --needed --quiet
    again pacman -U --noconfirm "$package"
    again pacman -S --noconfirm --needed --quiet xorg-server-xvfb xorg-xauth python ttf-dejavu
    remove='pacman -R --noconfirm flashdance'
    ;;
*) echo "What is $package?" >&2 && exit 2 ;;
esac

# Not as root, as nobody studies that way.
useradd --create-home learner
cd /home/learner
su learner -c "xvfb-run -a -s '-screen 0 1280x800x24' python3 /source/packaging/check.py --version $version \
    --program /usr/bin/flashdance --app /usr/lib/flashdance-app \
    --icon /usr/share/icons/hicolor/128x128/apps/dev.flashdance.app.png"
grep -q '^Exec="/usr/bin/flashdance" %f$' /usr/share/applications/dev.flashdance.app.desktop
$remove
if [ -e /usr/lib/flashdance-app ] || [ -e /usr/bin/flashdance ]; then echo "Removing it leaves files" >&2 && exit 1; fi
echo "Installed, tried and removed: $package"
