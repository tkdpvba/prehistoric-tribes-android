#!/usr/bin/env python3
"""Dựng lại 0/s, 0/t, 0/d0 (UTF-8, phân cách bằng '|') từ data/strings.json.

Gói bàn giao không có thư mục ngôn ngữ 0/ của JAR; nội dung đã được trích đầy đủ vào strings.json.
Dùng: python3 tools/rebuild_text.py data/strings.json <thư_mục_ra>
"""
import json
import os
import sys


def main(src, out):
    with open(src, encoding="utf-8") as fh:
        data = json.load(fh)
    os.makedirs(os.path.join(out, "0"), exist_ok=True)
    for name in ("s", "t", "d0"):
        items = data[name]["items"]
        assert not any("|" in item for item in items), name
        with open(os.path.join(out, "0", name), "wb") as fh:
            fh.write("|".join(items).encode("utf-8"))
        print(name, len(items), "mục")


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
