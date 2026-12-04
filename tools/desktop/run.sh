#!/bin/bash
# Biên dịch lớp tương thích và chạy game trên máy tính theo kịch bản (cần JDK 8 trở lên).
# Dùng: tools/desktop/run.sh <thư_mục_kết_quả> <lệnh>...   (xem các lệnh trong DesktopRunner.java)
set -e
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
OUT="$1"; shift
mkdir -p "$OUT/classes" "$OUT/shots" "$OUT/save"
javac -nowarn -encoding utf-8 -d "$OUT/classes" \
  $(find "$ROOT/app/src/main/java" -name '*.java' -not -path '*thoitiensu*') "$ROOT"/tools/desktop/*.java
java -Djava.awt.headless=true -Dtribes.debug=1 -Dtribes.assets="$ROOT/app/src/main/assets/game" \
  -cp "$OUT/classes:$ROOT/app/src/main/resources:$ROOT/app/libs/tribes-game.jar" \
  DesktopRunner 426 240 "$OUT/shots" "$OUT/save" "$@"
