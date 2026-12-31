#!/usr/bin/env python3
"""将已高清逐条核验的 737 张方言国际音标（IPA）小图替换为原生 Unicode IPA 文本。

同时顺带修正《延川县志·第四节 单字调与连读变调》(id=57346) 原网页中
「5甲 3/4〔...〕擦口 … 熟食/十一」区段内持续 45 个槽位的 +1 图片错位。
"""

import json
import re
import sqlite3
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
DB_PATH = ROOT / "data" / "xianzhi.db"
MC_DIR = ROOT / "data" / "missing_chars"
CAT_ROOT = ROOT / "tools" / "missing_chars_review" / "categorized"
MAP_PATH = Path(__file__).resolve().parent / "ipa_replacements.json"

# 《延川县志·第四节 单字调与连读变调》(id=57346) 原网页「5甲…十一」区段
# 原始文本里把 5甲 后的 3/4 图误放进了 〔...〕 内部，导致随后连续 45 张图全部右移 1 格，
# 直到「十一」漏掉自身音标图后才在「实习」「毒实」重新对齐。
# 在做图片→文本替换前，先把该区段恢复为正确槽位（保留全部 11 张五度标调折线图不变）。
FIX_57346_OLD = (
    "5甲〔⟦img:W020100417204595643406.JPG⟧〕  擦口⟦img:W020100417204595649169.JPG⟧    喝酒⟦img:W020100417204595646210.JPG⟧\n"
    "    切菜⟦img:W020100417204595809996.JPG⟧    插队⟦img:W020100417204595804263.JPG⟧ 5乙⟦img:W020100417204595808210.JPG⟧〔⟦img:W020100417204595807028.JPG⟧〕  吃奶⟦img:W020100417204595955354.JPG⟧    黑手⟦img:W020100417204595958293.JPG⟧\n"
    "    立夏⟦img:W020100417204595954445.JPG⟧    急病⟦img:W020100417204596113214.JPG⟧ 5甲5〔⟦img:W020100417204596113216.JPG⟧〕  割麦⟦img:W020100417204596111081.JPG⟧    瞎说⟦img:W020100417204596117561.JPG⟧ 5乙5〔⟦img:W020100417204596265029.JPG⟧〕  毕业⟦img:W020100417204596268815.JPG⟧    出色⟦img:W020100417204596262063.JPG⟧5甲6〔⟦img:W020100417204596264770.JPG⟧〕  结实⟦img:W020100417204596426308.JPG⟧    月蚀⟦img:W020100417204596429589.JPG⟧5乙6〔⟦img:W020100417204596428639.JPG⟧〕  目的⟦img:W020100417204596423312.JPG⟧    入伏⟦img:W020100417204596583697.JPG⟧\n"
    "    第一字短入61〔⟦img:W020100417204596582879.JPG⟧〕    读书⟦img:W020100417204596583222.JPG⟧    实心⟦img:W020100417204596586217.JPG⟧\n"
    "    白军 ⟦img:W020100417204596733504.JPG⟧    独身⟦img:W020100417204596731119.JPG⟧62〔⟦img:W020100417204596736146.JPG⟧〕    白糖⟦img:W020100417204596895573.JPG⟧    石门⟦img:W020100417204596890189.JPG⟧\n"
    "    熟人⟦img:W020100417204596894531.JPG⟧    服从⟦img:W020100417204596890576.JPG⟧6⟦img:W020100417204597045724.JPG⟧〔⟦img:W020100417204597041975.JPG⟧〕    服老⟦img:W020100417204597049143.JPG⟧    侄女⟦img:W020100417204597047752.JPG⟧\n"
    "    拾粪⟦img:W020100417204597208727.JPG⟧    熟练⟦img:W020100417204597204562.JPG⟧65〔⟦img:W020100417204597202277.JPG⟧〕    直说⟦img:W020100417204597202226.JPG⟧    十八⟦img:W020100417204597365687.JPG⟧ 66〔⟦img:W020100417204597363537.JPG⟧〕    熟食⟦img:W020100417204597518555.JPG⟧    十一⟦img:W020100417204597517121.JPG⟧"
)

FIX_57346_NEW = (
    "5甲⟦img:W020100417204595643406.JPG⟧〔⟦img:W020100417204595649169.JPG⟧〕  擦口⟦img:W020100417204595646210.JPG⟧    喝酒⟦img:W020100417204595809996.JPG⟧\n"
    "    切菜⟦img:W020100417204595804263.JPG⟧    插队⟦img:W020100417204595808210.JPG⟧ 5乙⟦img:W020100417204595807028.JPG⟧〔⟦img:W020100417204595955354.JPG⟧〕  吃奶⟦img:W020100417204595958293.JPG⟧    黑手⟦img:W020100417204595954445.JPG⟧\n"
    "    立夏⟦img:W020100417204596113214.JPG⟧    急病⟦img:W020100417204596113216.JPG⟧ 5甲5〔⟦img:W020100417204596111081.JPG⟧〕  割麦⟦img:W020100417204596117561.JPG⟧    瞎说⟦img:W020100417204596265029.JPG⟧ 5乙5〔⟦img:W020100417204596268815.JPG⟧〕  毕业⟦img:W020100417204596262063.JPG⟧    出色⟦img:W020100417204596264770.JPG⟧ 5甲6〔⟦img:W020100417204596426308.JPG⟧〕  结实⟦img:W020100417204596429589.JPG⟧    月蚀⟦img:W020100417204596428639.JPG⟧ 5乙6〔⟦img:W020100417204596423312.JPG⟧〕  目的⟦img:W020100417204596583697.JPG⟧    入伏⟦img:W020100417204596582879.JPG⟧\n"
    "    第一字短入61〔⟦img:W020100417204596583222.JPG⟧〕    读书⟦img:W020100417204596586217.JPG⟧    实心⟦img:W020100417204596733504.JPG⟧\n"
    "    白军⟦img:W020100417204596731119.JPG⟧    独身⟦img:W020100417204596736146.JPG⟧ 62〔⟦img:W020100417204596895573.JPG⟧〕    白糖⟦img:W020100417204596890189.JPG⟧    石门⟦img:W020100417204596894531.JPG⟧\n"
    "    熟人⟦img:W020100417204596890576.JPG⟧    服从⟦img:W020100417204597045724.JPG⟧ 6⟦img:W020100417204597041975.JPG⟧〔⟦img:W020100417204597049143.JPG⟧〕    服老⟦img:W020100417204597047752.JPG⟧    侄女⟦img:W020100417204597208727.JPG⟧\n"
    "    拾粪⟦img:W020100417204597204562.JPG⟧    熟练⟦img:W020100417204597202277.JPG⟧ 65〔⟦img:W020100417204597202226.JPG⟧〕    直说⟦img:W020100417204597365687.JPG⟧    十八⟦img:W020100417204597363537.JPG⟧ 66〔⟦img:W020100417204597518555.JPG⟧〕    熟食⟦img:W020100417204597517121.JPG⟧    十一"
)


def main():
    replacements = json.loads(MAP_PATH.read_text(encoding="utf-8"))
    print(f"Loaded {len(replacements)} IPA replacements from {MAP_PATH.name}")

    conn = sqlite3.connect(str(DB_PATH))
    cur = conn.cursor()
    cur2 = conn.cursor()

    markers = {f"⟦img:{fn}⟧": repl for fn, repl in replacements.items()}
    affected_blks = set()
    blk_cache = {}

    for blk, comp in cur.execute("SELECT blk, data FROM blocks ORDER BY blk").fetchall():
        raw = zlib.decompress(comp)
        if b"\xe2\x9f\xa6img:" not in raw:
            continue
        text = raw.decode("utf-8", errors="surrogateescape")
        if any(m in text for m in markers):
            affected_blks.add(blk)
            blk_cache[blk] = raw

    print(f"Found {len(affected_blks)} affected blocks.")

    # Regex to replace all ⟦img:FN⟧ in one pass per article (fast & avoids cascading)
    img_pat = re.compile(r"⟦img:([^⟧]+)⟧")

    total_art_edits = 0
    total_occ = 0
    hits_by_file = {}
    fixed_shift = False

    for blk in sorted(affected_blks):
        raw = blk_cache[blk]
        arts = cur2.execute(
            "SELECT id, off, nb FROM arts WHERE blk=? ORDER BY off", (blk,)
        ).fetchall()
        new_buf = bytearray()
        updates = []
        for aid, off, nb in arts:
            body = raw[off : off + nb].decode("utf-8")
            new_body = body

            if aid == 57346 and FIX_57346_OLD in new_body:
                new_body = new_body.replace(FIX_57346_OLD, FIX_57346_NEW, 1)
                fixed_shift = True

            def _sub(match):
                nonlocal total_occ
                fn = match.group(1)
                if fn in replacements:
                    hits_by_file[fn] = hits_by_file.get(fn, 0) + 1
                    total_occ += 1
                    return replacements[fn]
                return match.group(0)

            new_body = img_pat.sub(_sub, new_body)
            if new_body != body:
                total_art_edits += 1
            encoded = new_body.encode("utf-8")
            new_off = len(new_buf)
            new_buf.extend(encoded)
            updates.append((new_off, len(encoded), aid))

        new_comp = zlib.compress(bytes(new_buf), 9)
        cur2.execute("UPDATE blocks SET data=? WHERE blk=?", (new_comp, blk))
        cur2.executemany("UPDATE arts SET off=?, nb=? WHERE id=?", updates)

    conn.commit()
    qc = cur.execute("PRAGMA quick_check").fetchone()[0]
    conn.close()
    assert qc == "ok", f"DB quick_check failed: {qc}"
    print(f"id=57346 45-slot shift fixed: {fixed_shift}")

    # Double-check zero remaining DB references to any replaced filename
    conn = sqlite3.connect(str(DB_PATH))
    still_ref = 0
    for blk in sorted(affected_blks):
        raw = zlib.decompress(conn.execute("SELECT data FROM blocks WHERE blk=?", (blk,)).fetchone()[0])
        text = raw.decode("utf-8", errors="surrogateescape")
        for fn in hits_by_file:
            if f"⟦img:{fn}⟧" in text:
                still_ref += 1
    conn.close()
    assert still_ref == 0, f"Still referenced in DB: {still_ref}"

    # Remove replaced files from data/missing_chars and categorized copies
    removed = 0
    for fn in hits_by_file:
        p = MC_DIR / fn
        if p.exists():
            p.unlink()
            removed += 1
        if CAT_ROOT.exists():
            for sub in CAT_ROOT.iterdir():
                if sub.is_dir():
                    cp = sub / fn
                    if cp.exists():
                        cp.unlink()

    remaining = len([f for f in MC_DIR.iterdir() if f.is_file()])
    print(f"Replaced {total_occ} occurrences across {total_art_edits} articles ({len(hits_by_file)} unique files).")
    print(f"Removed {removed} files from missing_chars. Remaining missing_chars: {remaining}")
    unmatched = [fn for fn in replacements if fn not in hits_by_file]
    if unmatched:
        print(f"WARNING - {len(unmatched)} files not found in DB bodies:", unmatched[:10])


if __name__ == "__main__":
    main()
