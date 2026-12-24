#!/bin/sh
# Takes the app out of a disk image into a folder that is thrown away, and tries it there: packaging/check.py.
set -eu
here=$(cd "$(dirname "$0")/.." && pwd)
work=$(mktemp -d)
volume=$work/volume
trap 'hdiutil detach -quiet "$volume" 2> /dev/null || true; rm -rf "$work"' EXIT
hdiutil attach -quiet -nobrowse -readonly -mountpoint "$volume" "$1"
[ "$(readlink "$volume/Applications")" = /Applications ]
ditto "$volume/Flashdance.app" "$work/Flashdance.app"
hdiutil detach -quiet "$volume"
app=$work/Flashdance.app
codesign --verify --deep --strict "$app"
version=$("$here/version.sh")
for key in CFBundleShortVersionString CFBundleVersion; do
    [ "$(/usr/libexec/PlistBuddy -c "Print :$key" "$app/Contents/Info.plist")" = "$version" ]
done
case $1 in
*-arm64.dmg) chip=arm64 ;;
*) chip=x86_64 ;;
esac
[ "$(lipo -archs "$app/Contents/MacOS/Flashdance")" = $chip ]
python3 "$here/check.py" --program "$app/Contents/MacOS/Flashdance" --app "$app" --version "$version"
echo "Tried: $1"
