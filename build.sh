#!/bin/sh
# Builds the emulator without any IDE:  ./build.sh
# Result: out/emuSimpleRisc.jar   (run it with: java -jar out/emuSimpleRisc.jar)
set -e
cd "$(dirname "$0")"
rm -rf out/classes
mkdir -p out/classes
# --release 8 keeps the jar usable on older lab machines (needs JDK 9+ to compile; falls back otherwise)
if javac --release 8 -version >/dev/null 2>&1; then
    JAVAC_LEVEL="--release 8"
else
    JAVAC_LEVEL="-source 8 -target 8"
fi
javac $JAVAC_LEVEL -nowarn -encoding UTF-8 -d out/classes $(find src -name '*.java')
# non-Java resources: the bundled example programs
mkdir -p out/classes/simplerisc/examples
cp src/simplerisc/examples/* out/classes/simplerisc/examples/
jar cfe out/emuSimpleRisc.jar Main -C out/classes .
echo "Built out/emuSimpleRisc.jar"
