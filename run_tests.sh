#!/bin/sh
# Compiles the sources and the tests and runs both test suites:  ./run_tests.sh
set -e
cd "$(dirname "$0")"
rm -rf out/test-classes
mkdir -p out/test-classes/simplerisc/examples
if javac --release 8 -version >/dev/null 2>&1; then
    JAVAC_LEVEL="--release 8"
else
    JAVAC_LEVEL="-source 8 -target 8"
fi
javac $JAVAC_LEVEL -nowarn -encoding UTF-8 -d out/test-classes $(find src test -name '*.java')
cp src/simplerisc/examples/* out/test-classes/simplerisc/examples/
echo "== core (assembler, encoding, CPU, undo, debugger, legacy test cases, examples)"
java -cp out/test-classes simplerisc.core.CoreTests
echo "== ui controller (headless)"
java -Djava.awt.headless=true -cp out/test-classes simplerisc.ui.UiTests
