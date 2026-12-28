#!/usr/bin/env bash

set -euo pipefail

if [ "$#" -ne 2 ]; then
    echo "usage: $0 <deb> <desktop-localizations>" >&2
    exit 1
fi

DEB="$1"
LOCALIZATIONS="$2"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

dpkg-deb -R "$DEB" "$WORK/root"

# jpackage keeps the desktop entry in the application image and registers it from
# the package postinst script, so it is not under /usr/share/applications in the archive.
DESKTOP_FILE="$(find "$WORK/root" -type f -name '*.desktop' -print -quit)"
if [ -z "$DESKTOP_FILE" ]; then
    echo "No .desktop file found in $DEB" >&2
    exit 1
fi

while IFS= read -r line; do
    [ -z "$line" ] && continue
    KEY="${line%%=*}"
    if ! grep -Fq "$KEY=" "$DESKTOP_FILE"; then
        printf '%s\n' "$line" >> "$DESKTOP_FILE"
    fi
done < "$LOCALIZATIONS"

dpkg-deb --root-owner-group --build "$WORK/root" "$WORK/localized.deb"
mv "$WORK/localized.deb" "$DEB"
