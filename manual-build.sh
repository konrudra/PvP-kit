#!/usr/bin/env bash
# Manual (no-Gradle) build for the PvP Kit (Dock) mod.
# The Gradle daemon cannot talk over loopback TCP in this environment,
# so the working path is:
#   1. Compile the pure-Java unit tests and run them (no game needed).
#   2. javac all sources against the Yarn-named 1.21.1 client jar +
#      Fabric Loader + Fabric API (command v2 + lifecycle events v1).
#      The Fabric API jars in .manual/api-named/ were remapped from
#      intermediary to Yarn-named with tiny-remapper + mappings.tiny
#      (converted from rust-mod/.manual/mappings.srg).
#   3. Package classes + fabric.mod.json into pvpkit-1.0.0-named.jar.
#   4. Remap that jar Yarn-named -> intermediary (the names a real
#      Minecraft client actually runs with) into pvpkit-1.0.0.jar.
#      This is the step the Rust mod's manual build skips; without it
#      the mod would reference Yarn names at runtime and fail to load.
# On a normal machine, ./build.sh (Gradle + Fabric Loom) does the same.
set -euo pipefail
cd "$(dirname "$0")"
LOG="build.log"
exec > >(tee -a "$LOG") 2>&1

echo "=== Dock mod manual build: $(date -u +%FT%TZ) ==="
export JAVA_HOME="$HOME/workspace/tools/jdk-21.0.13.1+2"
export PATH="$JAVA_HOME/bin:$PATH"
RUST_MANUAL="$HOME/workspace/rust-mod/.manual"
CP="$RUST_MANUAL/client-named.jar:$RUST_MANUAL/fabric-loader-0.16.10.jar:$RUST_MANUAL/slf4j-api.jar:.manual/api-named/fabric-command-api-v2-0.102.0.jar:.manual/api-named/fabric-lifecycle-events-v1-0.102.0.jar:.manual/api-named/fabric-api-base-0.102.0.jar:$(echo .manual/libs/*.jar | tr ' ' ':')"

echo "--- javac (main) ---"
rm -rf .manual/classes .manual/test-classes && mkdir -p .manual/classes .manual/test-classes
javac --release 21 -proc:none -cp "$CP" -d .manual/classes \
	$(find src/main/java -name "*.java")

echo "--- javac + run unit tests (kept out of the shipped jar) ---"
javac --release 21 -proc:none -cp "$CP:.manual/classes" -d .manual/test-classes \
	$(find src/test/java -name "*.java")
java -cp ".manual/test-classes:.manual/classes:$CP" com.rudra.pvpkit.DockTest

echo "--- package named jar ---"
cp src/main/resources/fabric.mod.json .manual/classes/
jar --create --file .manual/pvpkit-1.0.0-named.jar -C .manual/classes .

echo "--- remap named -> intermediary ---"
# tiny-remapper merges into an existing output jar, so a stale jar would
# keep removed classes (e.g. the old DockTest.class) — delete it first.
rm -f pvpkit-1.0.0.jar
java -jar "$RUST_MANUAL/tiny-remapper.jar" .manual/pvpkit-1.0.0-named.jar pvpkit-1.0.0.jar \
	.manual/mappings.tiny named intermediary "$RUST_MANUAL/client-named.jar"
ls -lh pvpkit-1.0.0.jar
echo "--- jar contents ---"
unzip -l pvpkit-1.0.0.jar
echo "--- remap check (must show intermediary class names) ---"
javap -c -p -cp pvpkit-1.0.0.jar com.rudra.pvpkit.PvpKit | grep -o "net/minecraft/class_[0-9]*" | sort -u | head
echo "=== manual build OK ==="
