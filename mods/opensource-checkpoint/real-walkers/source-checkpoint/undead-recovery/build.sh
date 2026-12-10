#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
BASE=$(realpath ../real-walkers-combat-0.11.27.jar)
D=$(realpath ../../aeronautics-1211/dev)
J=$D/toolchain/jdk/usr/lib/jvm/java-21-openjdk-amd64/bin
ASM=$D/toolchain/gradle-9.2.1/lib/asm-9.8.jar
NEO=$D/build/moddev/artifacts
CP="$BASE:$NEO/neoforge-21.1.268.jar:$(paste -sd: "$D/build/moddev/clientLegacyClasspath.txt")"
mkdir -p output/overlay output/tools
"$J/javac" -proc:none --release 21 -cp "$CP" -d output/overlay $(find src -name '*.java')
"$J/javac" --release 21 -cp "$ASM" -d output/tools UndeadHook.java
"$J/java" -cp "output/tools:$ASM" UndeadHook "$BASE" output/overlay
python art.py output/overlay/assets/realwalkers/textures/entity/undead "$NEO/neoforge-21.1.268-client-extra-aka-minecraft-resources.jar"
cp "$BASE" output/real-walkers-undead-recovered-preview.jar
"$J/jar" --update --file output/real-walkers-undead-recovered-preview.jar -C output/overlay .
"$J/javap" -c -p -classpath output/real-walkers-undead-recovered-preview.jar 'dev.realwalkers.WalkerClient$Renderer' > output/renderer.bytecode
"$J/javap" -c -p -classpath output/real-walkers-undead-recovered-preview.jar dev.realwalkers.Walker > output/walker.bytecode
grep -q 'UndeadSix.render' output/renderer.bytecode
grep -q 'if_icmpne' output/renderer.bytecode
grep -q 'bipush .*6' output/walker.bytecode
sha256sum output/real-walkers-undead-recovered-preview.jar
