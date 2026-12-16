#!/usr/bin/env bash
# Downloads apktool next to this script. Needs Java 17+, Python 3, Android SDK build-tools + platform-tools.
set -e
cd "$(dirname "$0")"
mkdir -p bin
[ -f bin/apktool.jar ] || curl -fL -o bin/apktool.jar https://github.com/iBotPeaches/Apktool/releases/download/v2.11.1/apktool_2.11.1.jar
echo "apktool ready: $(pwd)/bin/apktool.jar"
