#!/usr/bin/env python3
"""扫描 data/missing_chars 与 data/xianzhi.db，生成标注工具索引 index_data.json。"""

import hashlib
import json
import os
import re
import sqlite3
import struct
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
DB_PATH = ROOT / "data" / "xianzhi.db"
MISSING_DIR = ROOT / "data" / "missing_chars"
OUT_PATH = Path(__file__).resolve().parent / "index_data.json"


def read_image_size(path: Path) -> tuple[int, int]:
    """零依赖读取 PNG / GIF / JPEG 宽高。"""
    try:
        with open(path, "rb") as f:
            head = f.read(32)
            # PNG
            if head[:8] == b"\x89PNG\r\n\x1a\n" and len(head) >= 24:
                w, h = struct.unpack(">II", head[16:24])
                return w, h
            # GIF
            if head[:6] in (b"GIF87a", b"GIF89a") and len(head) >= 10:
                w, h = struct.unpack("<HH", head[6:10])
                return w, h
            # JPEG
            if head[:2] == b"\xff\xd8":
                f.seek(2)
                while True:
                    b = f.read(1)
                    if not b:
                        break
                    if b != b"\xff":
                        continue
                    while b == b"\xff":
                        b = f.read(1)
                    if not b:
                        break
                    marker = b[0]
                    if marker in (0xD8, 0xD9, 0x01) or (0xD0 <= marker <= 0xD7):
                        continue
                    seg_len_bytes = f.read(2)
                    if len(seg_len_bytes) < 2:
                        break
                    seg_len = struct.unpack(">H", seg_len_bytes)[0]
                    if marker in (
                        0xC0, 0xC1, 0xC2, 0xC3,
                        0xC5, 0xC6, 0xC7,
                        0xC9, 0xCA, 0xCB,
                        0xCD, 0xCE, 0xCF,
                    ):
                        sof = f.read(5)
                        if len(sof) == 5:
                            h, w = struct.unpack(">HH", sof[1:5])
                            return w, h
                        break
                    f.seek(max(0, seg_len - 2), 1)
    except Exception:
        pass
    return 0, 0


def main():
    files = sorted(f for f in os.listdir(MISSING_DIR) if not f.startswith("."))
    groups: dict[str, dict] = {}
    file_to_hash: dict[str, str] = {}

    for fn in files:
        p = MISSING_DIR / fn
        data = p.read_bytes()
        h = hashlib.md5(data).hexdigest()
        file_to_hash[fn] = h
        if h not in groups:
            w, h_px = read_image_size(p)
            groups[h] = {
                "hash": h,
                "files": [fn],
                "width": w,
                "height": h_px,
                "bytes": len(data),
                "total_count": 0,
                "contexts": [],
            }
        else:
            groups[h]["files"].append(fn)

    conn = sqlite3.connect(str(DB_PATH))
    cur = conn.cursor()
    books = {bid: title for bid, title in cur.execute("SELECT id, title FROM books")}
    blocks = {blk: zlib.decompress(d) for blk, d in cur.execute("SELECT blk, data FROM blocks")}

    marker_re = re.compile(r"⟦img:([^⟧]+)⟧")
    for aid, book, title, blk, off, nb in cur.execute(
        "SELECT id, book, title, blk, off, nb FROM arts"
    ):
        text = blocks[blk][off : off + nb].decode("utf-8", "replace")
        if "⟦img:" not in text:
            continue
        for m in marker_re.finditer(text):
            fn = m.group(1)
            gh = file_to_hash.get(fn)
            if not gh:
                continue
            g = groups[gh]
            g["total_count"] += 1
            if len(g["contexts"]) < 5:
                before = text[max(0, m.start() - 22) : m.start()].replace("\n", " ").strip()
                after = text[m.end() : m.end() + 22].replace("\n", " ").strip()
                g["contexts"].append(
                    {
                        "art_id": aid,
                        "book": books.get(book, book),
                        "title": title,
                        "before": before,
                        "after": after,
                    }
                )
    conn.close()

    items = sorted(
        groups.values(),
        key=lambda x: (-x["total_count"], -len(x["files"]), x["files"][0]),
    )
    payload = {
        "total_files": len(files),
        "total_groups": len(items),
        "total_occurrences": sum(i["total_count"] for i in items),
        "items": items,
    }
    OUT_PATH.write_text(json.dumps(payload, ensure_ascii=False), encoding="utf-8")
    print(
        f"Generated {OUT_PATH}: {len(items)} unique groups "
        f"({len(files)} files, {payload['total_occurrences']} occurrences)"
    )


if __name__ == "__main__":
    main()
