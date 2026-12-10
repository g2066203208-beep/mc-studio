#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
BASE=$(realpath ../output/real-walkers-undead-recovered-preview.jar)
D=$(realpath ../../../aeronautics-1211/dev)
J=$D/toolchain/jdk/usr/lib/jvm/java-21-openjdk-amd64/bin
ASM=$D/toolchain/gradle-9.2.1/lib/asm-9.8.jar
CP="$BASE:$D/build/moddev/artifacts/neoforge-21.1.268.jar:$(paste -sd: "$D/build/moddev/clientLegacyClasspath.txt")"
mkdir -p tools
"$J/javac" -proc:none --release 21 -cp "$CP" -d overlay $(find src -name "*.java")
"$J/javac" --release 21 -cp "$ASM" -d tools ItemHook.java
"$J/java" -cp "tools:$ASM" ItemHook "$BASE" overlay
python models.py
cp "$BASE" real-walkers-undead-items-candidate.jar
"$J/jar" --update --file real-walkers-undead-items-candidate.jar -C overlay .
"$J/javap" -p -c -classpath real-walkers-undead-items-candidate.jar dev.realwalkers.Walkers | grep 'RestoredUndeadItems.register'
sha256sum real-walkers-undead-items-candidate.jar
