#!/bin/bash
# Gradle (Fabric Loom) build for the PvP Kit (Dock) mod.
# Logs everything to build.log in this directory.
# Note: in this sandbox the Gradle daemon cannot talk over loopback TCP,
# so the working path here is ./manual-build.sh. On a normal machine
# this script should work.
set -e
cd "$(dirname "$0")"
export JAVA_HOME="$HOME/workspace/tools/jdk-21.0.13.1+2"
export PATH="$JAVA_HOME/bin:$HOME/workspace/tools/gradle-8.9/bin:$PATH"
{
echo "=== Gradle build ==="
gradle build --no-daemon
echo "=== Built JAR ==="
ls -lh build/libs/
} 2>&1 | tee build.log
