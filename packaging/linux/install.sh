#!/bin/sh
# Installs Recto from the folder this script is in, for you alone or, with a prefix, for everybody:
#
#     ./install.sh              into ~/.local
#     sudo ./install.sh /usr/local
#     ./install.sh --remove [prefix]
#
# Your cards are in ~/.local/share/recto. Neither installing nor removing touches them.
set -eu
here=$(cd "$(dirname "$0")" && pwd)
remove=
if [ "${1:-}" = --remove ]; then remove=yes; shift; fi
prefix=${1:-$HOME/.local}
stage=${DESTDIR:-}
app=$stage$prefix/lib/recto-app
share=$stage$prefix/share

rm -rf "$app"
rm -f "$stage$prefix/bin/recto" "$share/applications/dev.recto.app.desktop" \
    "$share/mime/packages/dev.recto.app.xml" "$share/metainfo/dev.recto.app.metainfo.xml" \
    "$share"/icons/hicolor/*/apps/dev.recto.app.*

if [ -z "$remove" ]; then
    mkdir -p "$app" "$stage$prefix/bin" "$share/applications" "$share/mime/packages" "$share/metainfo"
    # Keeps the files' times, which Java may ask for before it uses the classes laid out for a quick start, and not their owner.
    tar -C "$here/Recto" -cf - . | tar -C "$app" -xof -
    ln -s ../lib/recto-app/bin/Recto "$stage$prefix/bin/recto"
    cp "$here/share/dev.recto.app.xml" "$share/mime/packages/"
    cp "$here/share/dev.recto.app.metainfo.xml" "$share/metainfo/"
    # Not every desktop looks for programs in ~/.local/bin.
    sed "s|^Exec=recto |Exec=\"$prefix/bin/recto\" |" "$here/share/dev.recto.app.desktop" \
        > "$share/applications/dev.recto.app.desktop"
    for icon in "$here"/share/icons/*.png; do
        size=$(basename "$icon" .png)
        mkdir -p "$share/icons/hicolor/${size}x$size/apps"
        cp "$icon" "$share/icons/hicolor/${size}x$size/apps/dev.recto.app.png"
    done
    mkdir -p "$share/icons/hicolor/scalable/apps"
    cp "$here/share/icons/dev.recto.app.svg" "$share/icons/hicolor/scalable/apps/"
fi

# A package's own tools do this for DESTDIR.
if [ -z "$stage" ]; then
    command -v update-desktop-database > /dev/null && update-desktop-database -q "$share/applications" || true
    command -v update-mime-database > /dev/null && [ -d "$share/mime/packages" ] &&
        update-mime-database "$share/mime" || true
fi
