#!/usr/bin/env python3
"""将从 content_images_sx.zip 聚类核验出的行内小图（音标、符号、生僻字等）批量替换为原生文本。

用法：
  python3 tools/missing_chars_review/apply_sx_rescue.py [--dry-run] [--map path/to/map.json]
默认读取 tools/missing_chars_review/sx_inline_replacements.json（格式：{filename: text}）。
"""

import argparse
import json
import re
import sqlite3
import sys
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
DB_PATH = ROOT / "data" / "xianzhi.db"
FONT_PATH = ROOT / "app" / "shared" / "src" / "commonMain" / "resources" / "fonts" / "xianzhi_cjk.ttf"
DEFAULT_MAP = Path(__file__).resolve().parent / "sx_inline_replacements.json"


def check_font_coverage(replacements: dict):
    try:
        from fontTools.ttLib import TTFont
    except ImportError:
        print("WARN: fontTools not available in this python; skipping font check (run with tools/font_expand/.venv/bin/python to enforce).")
        return
    tt = TTFont(str(FONT_PATH))
    cmap = set(tt.getBestCmap().keys())
    tt.close()
    chars = sorted(set("".join(replacements.values())))
    missing = [c for c in chars if ord(c) >= 0x20 and c not in "⟦⟧" and ord(c) not in cmap]
    if missing:
        print("ERROR: Missing glyphs in xianzhi_cjk.ttf:", [(c, hex(ord(c))) for c in missing])
        sys.exit(2)
    print(f"Font coverage 100% OK ({len(chars)} unique chars verified against xianzhi_cjk.ttf).")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--map", default=str(DEFAULT_MAP))
    ap.add_argument("--dry-run", action="store_true")
    args = ap.parse_args()

    map_path = Path(args.map)
    replacements = json.loads(map_path.read_text(encoding="utf-8"))
    print(f"Loaded {len(replacements)} replacements from {map_path}")
    check_font_coverage(replacements)

    conn = sqlite3.connect(str(DB_PATH))
    cur = conn.cursor()
    cur2 = conn.cursor()

    img_pat = re.compile(r"⟦img:([^⟧]+)⟧")
    affected_blks = []
    blk_cache = {}

    for blk, comp in cur.execute("SELECT blk, data FROM blocks ORDER BY blk").fetchall():
        raw = zlib.decompress(comp)
        if b"\xe2\x9f\xa6img:" not in raw:
            continue
        text = raw.decode("utf-8", errors="surrogateescape")
        found = False
        for m in img_pat.finditer(text):
            if m.group(1) in replacements:
                found = True
                break
        if found:
            affected_blks.append(blk)
            blk_cache[blk] = raw

    print(f"Found {len(affected_blks)} affected blocks.")

    total_arts = 0
    total_occ = 0
    hits_by_file = {}

    for blk in affected_blks:
        raw = blk_cache[blk]
        arts = cur2.execute("SELECT id, off, nb FROM arts WHERE blk=? ORDER BY off", (blk,)).fetchall()
        new_buf = bytearray()
        updates = []
        for aid, off, nb in arts:
            body = raw[off : off + nb].decode("utf-8")

            def _sub(match):
                nonlocal total_occ
                fn = match.group(1)
                if fn in replacements:
                    hits_by_file[fn] = hits_by_file.get(fn, 0) + 1
                    total_occ += 1
                    return replacements[fn]
                return match.group(0)

            new_body = img_pat.sub(_sub, body)
            if new_body != body:
                total_arts += 1
            if not args.dry_run:
                enc = new_body.encode("utf-8")
                updates.append((len(new_buf), len(enc), aid))
                new_buf.extend(enc)

        if not args.dry_run:
            cur2.execute("UPDATE blocks SET data=? WHERE blk=?", (zlib.compress(bytes(new_buf), 9), blk))
            cur2.executemany("UPDATE arts SET off=?, nb=? WHERE id=?", updates)

    if args.dry_run:
        print(f"[DRY RUN] Would replace {total_occ} occurrences across {total_arts} articles ({len(hits_by_file)} unique files).")
        conn.close()
        return

    conn.commit()
    qc = cur.execute("PRAGMA quick_check").fetchone()[0]
    assert qc == "ok", f"DB quick_check failed: {qc}"

    # Verify zero leftover references
    leftover = 0
    for blk in affected_blks:
        raw = zlib.decompress(cur.execute("SELECT data FROM blocks WHERE blk=?", (blk,)).fetchone()[0])
        text = raw.decode("utf-8", errors="surrogateescape")
        for m in img_pat.finditer(text):
            if m.group(1) in hits_by_file:
                leftover += 1
    conn.close()
    assert leftover == 0, f"Leftover refs found: {leftover}"
    print(f"Replaced {total_occ} occurrences across {total_arts} articles ({len(hits_by_file)} unique files). PRAGMA quick_check=ok.")


if __name__ == "__main__":
    main()
