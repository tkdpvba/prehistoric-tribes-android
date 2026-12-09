#!/bin/bash
# Biên dịch và chạy các kịch bản kiểm thử hành vi. Dùng: tools/desktop/test.sh [tên...]
set -e
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT
mkdir -p "$OUT/classes"
javac -nowarn -encoding utf-8 -d "$OUT/classes" \
  $(find "$ROOT/app/src/main/java" -name '*.java' -not -path '*thoitiensu*') "$ROOT"/tools/desktop/*.java
NAMES=${*:-store gestures audio pauseRace pauseLoading doubleTap saveFailure placing_save placing_load menu_save menu_load build_save build_load ui languageFrench features latency placeFlow arms armsStores armsSkill dialogue hackOne campaignWin oldMaps bigMap_save bigMap_load tapJump selectStill panCover difficulty}
BAD=0
for n in $NAMES; do
  echo "== $n"
  timeout 900 java ${SHOTS:+-Dtribes.shots=$SHOTS} -Djava.awt.headless=true -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 -Dtribes.assets="$ROOT/app/src/main/assets/game" \
    -cp "$OUT/classes:$ROOT/app/src/main/resources:$ROOT/app/libs/tribes-game.jar" \
    Tests "$n" "$OUT/save-${n%_*}" > "$OUT/$n.log" 2>&1 || BAD=1
  grep -E "^  (dat|HONG|DO)|^KET QUA|Exception|^\s+at " "$OUT/$n.log" | head -60
done
exit $BAD
