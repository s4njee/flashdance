#!/bin/sh
# Flashdance's version, from the one place where it is written.
sed -n 's/^flashdance = "\(.*\)"$/\1/p' "$(dirname "$0")/../gradle/libs.versions.toml"
