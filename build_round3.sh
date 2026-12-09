#!/usr/bin/env bash
# Fix-round-3 rebuild of ONLY the 5 supported PvP BOT v2.0.1 versions
# (user: "bs aur koi version extra ny" — 1.21.1, 1.21.11, 26.1.2, 26.3, 26.4).
# The other 11 jars in jars/ are left untouched; the upload step decides.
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
run121 1.21.11 1.21.11+build.6 0.141.7+1.21.11 0.20.1 src-1219
run26 26.1.2 0.155.4+26.1.2 0.20.1 src-26old
run26 26.3 0.169.0+26.3 0.20.1 src-26x
run26 26.4 0.169.2+26.4 0.20.1 src-264
echo "ALL DONE"
