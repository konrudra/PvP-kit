#!/usr/bin/env bash
# Build pvpkit v2 for ONE 1.21.x version (Yarn mappings, Java 21).
# Usage: ./build_121.sh 1.21.1
# Steps: remap client official->intermediary->named, remap Fabric API
# modules intermediary->named, javac sources + run unit tests, package,
# remap mod named->intermediary into jars/pvpkit-2.0.1-<ver>.jar.
set -euo pipefail
cd "$(dirname "$0")"
VER="$1"
YARN="$2"   # e.g. 1.21.1+build.3
API="$3"    # e.g. 0.116.19+1.21.1
LOADER="${4:-0.20.1}"
SRC="${SRC_DIR:-src}"
JAVA21="$HOME/workspace/tools/jdk-21.0.13.1+2"
export JAVA_HOME="$JAVA21"
export PATH="$JAVA21/bin:$PATH"
DL="downloads/$VER"
W="build/$VER"
TR="$HOME/workspace/rust-mod/.manual/tiny-remapper.jar"
SLF4J="$HOME/workspace/rust-mod/.manual/slf4j-api.jar"
OUT="jars/pvpkit-2.0.1-${VER}.jar"
mkdir -p "$W" jars
LOG="build/$VER-build.log"
exec > >(tee "$LOG") 2>&1

echo "=== pvpkit v2 build: $VER (yarn $YARN, api $API, loader $LOADER) ==="

# --- libraries (compile classpath) ---
python3 download_libs.py "$VER"

# --- extract mappings ---
mkdir -p "$W/mappings"
unzip -p "$DL/intermediary-${VER}-v2.jar" mappings/mappings.tiny > "$W/mappings/intermediary.tiny"
unzip -p "$DL/yarn-${YARN}-v2.jar" mappings/mappings.tiny > "$W/mappings/yarn.tiny"

# --- remap client: official -> intermediary -> named ---
if [ ! -f "$W/client-intermediary.jar" ]; then
  echo "--- remap client official->intermediary ---"
  java -jar "$TR" "$DL/client-${VER}.jar" "$W/client-intermediary.jar" \
    "$W/mappings/intermediary.tiny" official intermediary "$DL/client-${VER}.jar"
fi
if [ ! -f "$W/client-named.jar" ]; then
  echo "--- remap client intermediary->named ---"
  java -jar "$TR" "$W/client-intermediary.jar" "$W/client-named.jar" \
    "$W/mappings/yarn.tiny" intermediary named "$W/client-intermediary.jar"
fi

# --- extract + remap Fabric API modules (only the ones the mod uses) ---
mkdir -p "$W/api-named"
for mod in fabric-api-base fabric-command-api-v2 fabric-lifecycle-events-v1 fabric-entity-events-v1 fabric-events-interaction-v0; do
  src=$(unzip -l "$DL/fabric-api-${API}.jar" "META-INF/jars/${mod}-*.jar" | grep "META-INF/jars/${mod}-" | awk '{print $4}' | head -1)
  base=$(basename "$src")
  if [ ! -f "$W/api-named/$base" ]; then
    echo "--- remap api module $base ---"
    unzip -p "$DL/fabric-api-${API}.jar" "$src" > "$W/$base"
    java -jar "$TR" "$W/$base" "$W/api-named/$base" \
      "$W/mappings/yarn.tiny" intermediary named "$W/client-named.jar"
    rm -f "$W/$base"
  fi
done

API_NAMED=$(echo "$W"/api-named/*.jar | tr ' ' ':')
CP="$W/client-named.jar:$DL/fabric-loader-${LOADER}.jar:$SLF4J:$API_NAMED:$(echo $DL/libs/*.jar | tr ' ' ':')"

# --- javac (main) ---
echo "--- javac (main) ---"
rm -rf "$W/classes" "$W/test-classes" && mkdir -p "$W/classes" "$W/test-classes"
javac --release 21 -proc:none -cp "$CP" -d "$W/classes" \
  $(find "$SRC/main/java" -name "*.java")

# --- unit tests ---
echo "--- javac + run unit tests ---"
javac --release 21 -proc:none -cp "$CP:$W/classes" -d "$W/test-classes" \
  $(find "$SRC/test/java" -name "*.java")
java -cp "$W/test-classes:$W/classes:$CP" com.rudra.pvpkit.DockTest

# --- fabric.mod.json for this version ---
mkdir -p "$W/modjson"
python3 - "$VER" "$API" "$LOADER" <<'PYEOF'
import json, sys
ver, api, loader = sys.argv[1], sys.argv[2], sys.argv[3]
fm = {
  "schemaVersion": 1,
  "id": "pvpkit",
  "version": "2.0.1",
  "name": "PvP BOT",
  "description": "PvP Kit — full enchanted netherite PvP kit (/dockkit, /pvpkit) and Dok, the fake-player fighting bot (/dock spawn). Server-side mod by Rudra.",
  "authors": ["Rudra"],
  "contact": {"homepage": "https://modrinth.com/resourcepack/rudra-smp-pack"},
  "license": "MIT",
  "environment": "*",
  "entrypoints": {"main": ["com.rudra.pvpkit.DockMod"]},
  "depends": {
    "fabricloader": ">=" + loader,
    "fabric-api": ">=" + api,
    "minecraft": "~" + ver
  }
}
with open(f"build/{ver}/modjson/fabric.mod.json", "w") as f:
    json.dump(fm, f, indent=2)
PYEOF

# --- package named jar, then remap to intermediary ---
echo "--- package + remap named->intermediary ---"
cp "$W/modjson/fabric.mod.json" "$W/classes/"
jar --create --file "$W/pvpkit-2.0.1-${VER}-named.jar" -C "$W/classes" .
rm -f "$OUT"
java -jar "$TR" "$W/pvpkit-2.0.1-${VER}-named.jar" "$OUT" \
  "$W/mappings/yarn.tiny" named intermediary "$W/client-named.jar"
ls -lh "$OUT"
unzip -l "$OUT"
echo "--- remap check (must show intermediary class names) ---"
javap -c -p -cp "$OUT" com.rudra.pvpkit.PvpKit | grep -o "net/minecraft/class_[0-9]*" | sort -u | head || true
echo "--- fabric.mod.json in jar ---"
unzip -p "$OUT" fabric.mod.json
echo "=== build OK: $OUT ==="
