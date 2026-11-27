#!/bin/sh
set -eu

version=8.9
checksum=d725d707bfabd4dfdc958c624003b3c80accc03f7037b5122c4b1d0ef15cecab
root=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
cache="$root/.gradle/distribution"
dist="$cache/gradle-$version"
if [ ! -x "$dist/bin/gradle" ]; then
    mkdir -p "$cache"
    temporary=$(mktemp -d "$cache/download.XXXXXXXX")
    trap 'rm -rf "$temporary"' EXIT HUP INT TERM
    archive="$temporary/gradle.zip"
    curl --fail --silent --show-error --location --retry 2 --connect-timeout 15 \
        "https://services.gradle.org/distributions/gradle-$version-bin.zip" -o "$archive"
    printf '%s  %s\n' "$checksum" "$archive" | sha256sum -c -
    unzip -q "$archive" -d "$temporary"
    mv -Tn "$temporary/gradle-$version" "$dist"
    rm -rf "$temporary"
    trap - EXIT HUP INT TERM
fi
exec "$dist/bin/gradle" -p "$root" "$@"
