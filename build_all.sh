#!/usr/bin/env bash
# Full rebuild of ALL 16 PvP BOT v2 versions with the final code.
set -u
cd "$(dirname "$0")"

run121() { # ver yarn api loader srcdir
  local ver="$1" yarn="$2" api="$3" loader="$4" srcdir="${5:-src}"
  echo "########## $ver ##########"
  ln -sf ../fabric-loader-0.20.1.jar "downloads/$ver/fabric-loader-0.20.1.jar" 2>/dev/null || true
  if SRC_DIR="$srcdir" ./build_121.sh "$ver" "$yarn" "$api" "$loader" > "build/$ver-final.log" 2>&1; then
    echo "OK $ver"
  else
    echo "FAIL $ver — see build/$ver-final.log"
    tail -20 "build/$ver-final.log"
  fi
}

run26() { # ver api loader srcdir
  local ver="$1" api="$2" loader="$3" srcdir="$4"
  echo "########## $ver ##########"
  if SRC_DIR="$srcdir" ./build_26.sh "$ver" "$api" "$loader" > "build/$ver-final.log" 2>&1; then
    echo "OK $ver"
  else
    echo "FAIL $ver — see build/$ver-final.log"
    tail -20 "build/$ver-final.log"
  fi
}

run121 1.21.1 1.21.1+build.3 0.116.19+1.21.1 0.20.1 src
run121 1.21.2 1.21.2+build.1 0.106.1+1.21.2 0.20.1 src-1212
run121 1.21.3 1.21.3+build.2 0.114.1+1.21.3 0.20.1 src-1212
run121 1.21.4 1.21.4+build.8 0.119.4+1.21.4 0.20.1 src-1212
run121 1.21.5 1.21.5+build.1 0.128.2+1.21.5 0.20.1 src-1215
run121 1.21.6 1.21.6+build.1 0.128.2+1.21.6 0.20.1 src-1216
run121 1.21.7 1.21.7+build.8 0.129.0+1.21.7 0.20.1 src-1216
run121 1.21.8 1.21.8+build.1 0.136.1+1.21.8 0.20.1 src-1216
run121 1.21.9 1.21.9+build.1 0.134.1+1.21.9 0.20.1 src-1219
run121 1.21.10 1.21.10+build.3 0.138.4+1.21.10 0.20.1 src-1219
run121 1.21.11 1.21.11+build.6 0.141.7+1.21.11 0.20.1 src-1219
run26 26.3 0.169.0+26.3 0.20.1 src-26x
run26 26.4 0.169.2+26.4 0.20.1 src-264
run26 26.2 0.161.1+26.2 0.20.1 src-262
run26 26.1.2 0.155.4+26.1.2 0.20.1 src-26old
run26 26.1.1 0.155.4+26.1.2 0.20.1 src-26old
run26 26.1 0.155.4+26.1.2 0.20.1 src-26old
echo "ALL DONE"
