#!/usr/bin/env python3
"""Sinh app/libs/tribes-game.jar (mã game) và app/src/main/assets/game/ (tài nguyên).

File gốc trong game/original không bị sửa; mọi thay đổi chỉ nằm trong phần sinh ra.
Dùng: python3 tools/build_game_jar.py [--width 426] [--no-patch] [--jar ...] [--assets ...]
"""
import argparse
import os
import shutil
import subprocess
import sys
import tempfile
import zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(ROOT, "tools"))

import classfile     # noqa: E402
import dex_fix       # noqa: E402
import rebuild_text  # noqa: E402
import widescreen    # noqa: E402

CLASSES = ["tribes", "a", "b", "c", "d", "e", "f", "H"]
RESOURCES = ["a", "icon.png", "l0", "l1", "l2", "ma", "pd0", "pi0", "pi8", "pi9", "sa"]


def widen(files):
    """Mở rộng byte -> short trong lớp b, f, H (tools/widen/Widen.java, dùng ASM trong tools/lib)."""
    with tempfile.TemporaryDirectory() as tmp:
        src, dst = os.path.join(tmp, "in"), os.path.join(tmp, "out")
        os.makedirs(src)
        for name, data in files.items():
            with open(os.path.join(src, name), "wb") as fh:
                fh.write(bytes(data))
        tools = os.path.join(ROOT, "tools")
        build = os.path.join(tmp, "classes")
        os.makedirs(build)
        cp = os.path.join(tools, "lib", "asm-jb.jar")
        subprocess.run(["javac", "-nowarn", "-cp", cp, "-d", build,
                        os.path.join(tools, "widen", "Widen.java")], check=True)
        subprocess.run(["java", "-Drestride.arrays=1", "-Drestride.win=" + os.environ.get("RESTRIDE_WIN", "6")] + (["-Drestride.list=" + os.environ["RESTRIDE_LIST"]] if os.environ.get("RESTRIDE_LIST") else []) + (["-Drestride.trace=1"] if os.environ.get("RESTRIDE_TRACE") else []) + ["-cp", cp + os.pathsep + build, "Widen", src, dst], check=True)
        for name in list(files):
            with open(os.path.join(dst, name), "rb") as fh:
                files[name] = bytearray(fh.read())


def restride(files):
    """Đổi bố cục bảng thực thể (tools/widen/Restride.java + app/.../host/EntityLayout.java), chạy sau Widen."""
    with tempfile.TemporaryDirectory() as tmp:
        src, dst = os.path.join(tmp, "in"), os.path.join(tmp, "out")
        os.makedirs(src)
        for name, data in files.items():
            with open(os.path.join(src, name), "wb") as fh:
                fh.write(bytes(data))
        tools = os.path.join(ROOT, "tools")
        build = os.path.join(tmp, "classes")
        os.makedirs(build)
        cp = os.path.join(tools, "lib", "asm-jb.jar")
        layout = os.path.join(ROOT, "app", "src", "main", "java", "vn", "bolac", "host", "EntityLayout.java")
        subprocess.run(["javac", "-nowarn", "-cp", cp, "-d", build, layout,
                        os.path.join(tools, "widen", "Restride.java")], check=True)
        subprocess.run(["java", "-Drestride.arrays=1", "-Drestride.win=" + os.environ.get("RESTRIDE_WIN", "6")] + (["-Drestride.list=" + os.environ["RESTRIDE_LIST"]] if os.environ.get("RESTRIDE_LIST") else []) + (["-Drestride.trace=1"] if os.environ.get("RESTRIDE_TRACE") else []) + ["-cp", cp + os.pathsep + build, "Restride", src, dst,
                        os.path.join(tools, "widen", "idrules.txt")], check=True)
        for name in list(files):
            with open(os.path.join(dst, name), "rb") as fh:
                files[name] = bytearray(fh.read())


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--width", type=int, default=426)
    ap.add_argument("--jar", default=os.path.join(ROOT, "app", "libs", "tribes-game.jar"))
    ap.add_argument("--assets", default=os.path.join(ROOT, "app", "src", "main", "assets", "game"))
    ap.add_argument("--no-patch", action="store_true")
    ap.add_argument("--old-layout", action="store_true", help="bỏ bước đổi bố cục bảng thực thể (dựng bản chuẩn M1)")
    args = ap.parse_args()

    original = os.path.join(ROOT, "game", "original")
    files = {}
    for name in CLASSES:
        with open(os.path.join(original, name + ".class"), "rb") as fh:
            files[name + ".class"] = bytearray(fh.read())
    if not args.no_patch:
        widescreen.apply(files, args.width)
    redirected = 0
    callee = ("java/lang/Class", "getResourceAsStream", "(Ljava/lang/String;)Ljava/io/InputStream;")
    target = ("vn/bolac/host/Res", "open",
              "(Ljava/lang/Class;Ljava/lang/String;)Ljava/io/InputStream;")
    for name in list(files):
        files[name], n = classfile.redirect_calls(files[name], callee, target)
        redirected += n
    dex_fix.apply(files)
    if not args.no_patch:
        widen(files)
        if not args.old_layout:
            restride(files)

    os.makedirs(os.path.dirname(os.path.abspath(args.jar)), exist_ok=True)
    with zipfile.ZipFile(args.jar, "w", zipfile.ZIP_DEFLATED) as jar:
        for name in sorted(files):
            info = zipfile.ZipInfo(name, date_time=(2020, 1, 1, 0, 0, 0))
            info.compress_type = zipfile.ZIP_DEFLATED
            jar.writestr(info, bytes(files[name]))

    shutil.rmtree(args.assets, ignore_errors=True)
    os.makedirs(args.assets)
    for name in RESOURCES:
        shutil.copyfile(os.path.join(original, name), os.path.join(args.assets, name))
    rebuild_text.main(os.path.join(ROOT, "game", "data", "strings.json"), args.assets)
    print(f"jar: {args.jar} ({os.path.getsize(args.jar)} byte, {redirected} loi goi tai nguyen)")
    print("tai nguyen:", args.assets)


if __name__ == "__main__":
    main()
