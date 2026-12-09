#!/usr/bin/env bash
# Build pvpkit v2 for ONE 26.x version (Mojang names, Java 25, no remap).
# Usage: ./build_26.sh 26.3 0.169.0+26.3
set -euo pipefail
cd "$(dirname "$0")"
VER="$1"
API="$2"
LOADER="${3:-0.20.1}"
SRC="${SRC_DIR:-src-26x}"   # src-26x for 26.3; src-26old for 26.1–26.2 (no Prediction class yet)
JAVA25="$HOME/workspace/pvpkit-v2/downloads/jdk-25.0.5.1+2"
export JAVA_HOME="$JAVA25"
export PATH="$JAVA25/bin:$PATH"
DL="downloads/$VER"
W="build/$VER"
SLF4J="$HOME/workspace/rust-mod/.manual/slf4j-api.jar"
OUT="jars/pvpkit-2.0.1-${VER}.jar"
mkdir -p "$W" jars
LOG="build/$VER-build.log"
exec > >(tee "$LOG") 2>&1

echo "=== pvpkit v2 build: $VER (api $API, loader $LOADER, Java 25) ==="

# --- libraries (compile classpath) ---
python3 download_libs.py "$VER"

# --- extract Fabric API modules (already Mojang-named, no remap) ---
mkdir -p "$W/api"
for mod in fabric-api-base fabric-command-api-v2 fabric-lifecycle-events-v1 fabric-entity-events-v1 fabric-events-interaction-v0; do
  src=$(unzip -l "$DL/fabric-api-${API}.jar" "META-INF/jars/${mod}-*.jar" | grep "META-INF/jars/${mod}-" | awk '{print $4}' | head -1)
  base=$(basename "$src")
  if [ ! -f "$W/api/$base" ]; then
    echo "--- extract api module $base ---"
    unzip -p "$DL/fabric-api-${API}.jar" "$src" > "$W/api/$base"
  fi
done

CP="$DL/client-${VER}.jar:$DL/fabric-loader-${LOADER}.jar:$SLF4J:$(echo $W/api/*.jar | tr ' ' ':'):$(echo $DL/libs/*.jar | tr ' ' ':')"

# --- javac (main) ---
echo "--- javac (main) ---"
rm -rf "$W/classes" "$W/test-classes" && mkdir -p "$W/classes" "$W/test-classes"
javac --release 25 -proc:none -cp "$CP" -d "$W/classes" \
  $(find "$SRC/main/java" -name "*.java")

# --- unit tests ---
echo "--- javac + run unit tests ---"
javac --release 25 -proc:none -cp "$CP:$W/classes" -d "$W/test-classes" \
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
  "description": "PvP BOT v2 — full enchanted netherite PvP kit (/dockkit, /pvpkit, armour auto-equipped) and Dok, the fake-player fighting bot (/dock spawn [1-5]). Plus /dock arena (110x90 Roman colosseum, protected, with trading hall) and /dock shop (diamond shopkeeper + Diamond Dok). Server-side mod by Rudra.",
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

# --- package (no remap on 26.x — the game is unobfuscated) ---
echo "--- package ---"
cp "$W/modjson/fabric.mod.json" "$W/classes/"
rm -f "$OUT"
jar --create --file "$OUT" -C "$W/classes" .
ls -lh "$OUT"
unzip -l "$OUT"
echo "--- Mojang-names check (must show net/minecraft/server/level/ServerPlayer) ---"
javap -c -p -cp "$OUT" com.rudra.pvpkit.DockBot | grep -o "net/minecraft/server/level/ServerPlayer" | sort -u | head || true
echo "--- fabric.mod.json in jar ---"
unzip -p "$OUT" fabric.mod.json
echo "=== build OK: $OUT ==="
