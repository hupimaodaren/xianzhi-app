#!/usr/bin/env python3
"""将 PackInlineGlyphs 生成的 4-bit 灰度压缩行内小图块与索引导入 data/xianzhi.db。

导入表结构：
  inline_glyphs(name TEXT PRIMARY KEY, blk INT, off INT, nb INT, w INT, h INT)
  inline_glyph_blocks(blk INTEGER PRIMARY KEY, data BLOB)
"""

import argparse
import sqlite3
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
DB_PATH = ROOT / "data" / "xianzhi.db"


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("packed_dir", help="包含 inline_glyphs_index.tsv 与 blocks/blk_*.zlib 的目录")
    ap.add_argument("--db", default=str(DB_PATH))
    args = ap.parse_args()

    pdir = Path(args.packed_dir)
    idx_path = pdir / "inline_glyphs_index.tsv"
    blk_dir = pdir / "blocks"
    db_path = Path(args.db)

    old_mb = db_path.stat().st_size / 1024 / 1024
    conn = sqlite3.connect(str(db_path))
    cur = conn.cursor()

    cur.executescript(
        """
        DROP TABLE IF EXISTS inline_glyphs;
        DROP TABLE IF EXISTS inline_glyph_blocks;
        CREATE TABLE inline_glyphs (
            name TEXT PRIMARY KEY,
            blk  INT NOT NULL,
            off  INT NOT NULL,
            nb   INT NOT NULL,
            w    INT NOT NULL,
            h    INT NOT NULL
        );
        CREATE TABLE inline_glyph_blocks (
            blk  INTEGER PRIMARY KEY,
            data BLOB NOT NULL
        );
        """
    )

    blocks = []
    for f in sorted(blk_dir.glob("blk_*.zlib")):
        blk_id = int(f.stem.split("_")[1])
        blocks.append((blk_id, f.read_bytes()))
    cur.executemany("INSERT INTO inline_glyph_blocks(blk, data) VALUES (?, ?)", blocks)

    rows = []
    for ln in idx_path.read_text(encoding="utf-8").splitlines():
        if not ln.strip():
            continue
        name, blk, off, nb, w, h = ln.split("\t")
        rows.append((name, int(blk), int(off), int(nb), int(w), int(h)))
    cur.executemany(
        "INSERT INTO inline_glyphs(name, blk, off, nb, w, h) VALUES (?, ?, ?, ?, ?, ?)",
        rows,
    )

    conn.commit()
    qc = cur.execute("PRAGMA quick_check").fetchone()[0]
    g_cnt = cur.execute("SELECT COUNT(*) FROM inline_glyphs").fetchone()[0]
    b_cnt = cur.execute("SELECT COUNT(*) FROM inline_glyph_blocks").fetchone()[0]
    conn.close()
    assert qc == "ok", f"DB quick_check failed: {qc}"

    new_mb = db_path.stat().st_size / 1024 / 1024
    print(f"Imported {g_cnt} inline glyphs across {b_cnt} blocks into {db_path.name}.")
    print(f"DB size: {old_mb:.2f} MB -> {new_mb:.2f} MB (+{new_mb - old_mb:.2f} MB). PRAGMA quick_check=ok.")


if __name__ == "__main__":
    main()
