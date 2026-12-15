#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "$0")"
mkdir -p build/classes
"${JAVA_HOME:?Set JAVA_HOME to a JDK 21 folder}/bin/javac" --release 21 -d build/classes $(find src/main/java src/test/java -name '*.java' |sort)
cp -R src/main/resources/. build/classes/
"$JAVA_HOME/bin/java" -cp build/classes dev.realwalkers.armor.ArmorWhiteModelTest

"$JAVA_HOME/bin/java" -Djava.awt.headless=true -cp build/classes dev.realwalkers.material.PixelFacetMaterialsTest
