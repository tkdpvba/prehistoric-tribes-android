#!/bin/bash
# So sánh vết mô phỏng hiện tại với vết chuẩn (tools/desktop/golden). Khi dân <= 50 và công trình <= 30, mọi dòng
# phải giống hệt bản chuẩn; lệch ở nhịp nào là thay đổi đã làm sai mô phỏng ở khoảng nhịp đó.
# Dùng: tools/desktop/compare_trace.sh [số nhịp, mặc định 1500]   (chạy mất khoảng 2-3 phút)
set -e
cd "$(dirname "$0")/../.."
N=${1:-1500}
D=/tmp/q/cmpbuild; mkdir -p $D /tmp/q/cmpout
javac -nowarn -encoding utf-8 -d $D $(find app/src/main/java -name '*.java' -not -path '*thoitiensu*') tools/desktop/*.java
java -Djava.awt.headless=true -Dtribes.np=50 -Dtribes.nb=30 -Dtribes.ticks=$N -Dtribes.assets=$PWD/app/src/main/assets/game \
  -cp "$D:app/src/main/resources:app/libs/tribes-game.jar" Tests trace /tmp/q/cmpout | grep '^TRACE' > /tmp/q/cmpout/trace.txt
head -n $(( N / 50 + 1 )) tools/desktop/golden/trace_map5_1500.txt > /tmp/q/cmpout/golden.txt
if diff -q /tmp/q/cmpout/golden.txt /tmp/q/cmpout/trace.txt >/dev/null; then echo "GIONG BAN CHUAN ($N nhip)"; else echo "LECH SO VOI BAN CHUAN:"; diff /tmp/q/cmpout/golden.txt /tmp/q/cmpout/trace.txt | head -5; exit 1; fi
