#!/usr/bin/env python3
"""从原 content_images_sx.zip 中剔除已转原生文本（sx_inline_replacements.json）
及已打包进数据库（inline_glyphs 表）的行内小图，生成瘦身版 content_images_sx.zip。

用法：
  python3 tools/missing_chars_review/build_slim_content_zip.py \
      data/content_images_sx.zip data/content_images_sx_slim.zip
"""

import argparse
import json
import sqlite3
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
DB_PATH = ROOT / "data" / "xianzhi.db"
REPL_PATH = Path(__file__).resolve().parent / "sx_inline_replacements.json"


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("src_zip")
    ap.add_argument("dst_zip")
    ap.add_argument("--db", default=str(DB_PATH))
    args = ap.parse_args()

    drop_names = set(json.loads(REPL_PATH.read_text(encoding="utf-8")).keys())
    conn = sqlite3.connect(args.db)
    packed_names = {r[0] for r in conn.execute("SELECT name FROM inline_glyphs").fetchall()}
    conn.close()
    drop_names |= packed_names
    print(f"Will prune {len(drop_names)} rescued/packed inline glyph files from {args.src_zip}")

    kept = 0
    pruned = 0
    pruned_bytes = 0
    with zipfile.ZipFile(args.src_zip, "r") as zin, zipfile.ZipFile(args.dst_zip, "w") as zout:
        for info in zin.infolist():
            if info.is_dir():
                continue
            base = info.filename.rsplit("/", 1)[-1]
            if base in drop_names:
                pruned += 1
                pruned_bytes += info.compress_size
                continue
            raw = zin.read(info.filename)
            # 保持原压缩方式（JPG/PNG 通常用 STORED 避免二次压缩耗时）
            zout.writestr(info, raw, compress_type=info.compress_type)
            kept += 1

    old_mb = Path(args.src_zip).stat().st_size / 1024 / 1024
    new_mb = Path(args.dst_zip).stat().st_size / 1024 / 1024
    print(f"Kept {kept} files, pruned {pruned} files ({pruned_bytes/1024/1024:.1f} MB).")
    print(f"Zip size: {old_mb:.1f} MB -> {new_mb:.1f} MB (-{old_mb - new_mb:.1f} MB)")


if __name__ == "__main__":
    main()
