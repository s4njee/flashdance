#!/bin/sh
# Installs Flashdance from the folder this script is in, for you alone or, with a prefix, for everybody:
#
#     ./install.sh              into ~/.local
#     sudo ./install.sh /usr/local
#     ./install.sh --remove [prefix]
#
# Your cards are in ~/.local/share/flashdance. Neither installing nor removing touches them.
set -eu
here=$(cd "$(dirname "$0")" && pwd)
remove=
if [ "${1:-}" = --remove ]; then remove=yes; shift; fi
prefix=${1:-$HOME/.local}
stage=${DESTDIR:-}
app=$stage$prefix/lib/flashdance-app
share=$stage$prefix/share

rm -rf "$app"
rm -f "$stage$prefix/bin/flashdance" "$share/applications/dev.flashdance.app.desktop" \
    "$share/mime/packages/dev.flashdance.app.xml" "$share/metainfo/dev.flashdance.app.metainfo.xml" \
    "$share"/icons/hicolor/*/apps/dev.flashdance.app.*

if [ -z "$remove" ]; then
    mkdir -p "$app" "$stage$prefix/bin" "$share/applications" "$share/mime/packages" "$share/metainfo"
    # Keeps the files' times, which Java may ask for before it uses the classes laid out for a quick start, and not their owner.
    tar -C "$here/Flashdance" -cf - . | tar -C "$app" -xof -
    ln -s ../lib/flashdance-app/bin/Flashdance "$stage$prefix/bin/flashdance"
    cp "$here/share/dev.flashdance.app.xml" "$share/mime/packages/"
    cp "$here/share/dev.flashdance.app.metainfo.xml" "$share/metainfo/"
    # Not every desktop looks for programs in ~/.local/bin.
    sed "s|^Exec=flashdance |Exec=\"$prefix/bin/flashdance\" |" "$here/share/dev.flashdance.app.desktop" \
        > "$share/applications/dev.flashdance.app.desktop"
    for icon in "$here"/share/icons/*.png; do
        size=$(basename "$icon" .png)
        mkdir -p "$share/icons/hicolor/${size}x$size/apps"
        cp "$icon" "$share/icons/hicolor/${size}x$size/apps/dev.flashdance.app.png"
    done
    mkdir -p "$share/icons/hicolor/scalable/apps"
    cp "$here/share/icons/dev.flashdance.app.svg" "$share/icons/hicolor/scalable/apps/"
fi

# A package's own tools do this for DESTDIR.
if [ -z "$stage" ]; then
    command -v update-desktop-database > /dev/null && update-desktop-database -q "$share/applications" || true
    command -v update-mime-database > /dev/null && [ -d "$share/mime/packages" ] &&
        update-mime-database "$share/mime" || true
fi
