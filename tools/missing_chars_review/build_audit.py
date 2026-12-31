#!/usr/bin/env python3
"""对比原始 data-v3/xianzhi.db 与当前 data/xianzhi.db，生成已替换生僻字核对数据 audit_data.json。"""

import difflib
import hashlib
import json
import os
import re
import sqlite3
import zipfile
import zlib
from collections import defaultdict
from pathlib import Path

TOOL_DIR = Path(__file__).resolve().parent
ROOT = TOOL_DIR.parents[1]
ORIG_DIR = TOOL_DIR / "audit_orig"
ORIG_DB = ORIG_DIR / "xianzhi.db"
ORIG_IMG_DIR = ORIG_DIR / "imgs"
CUR_DB = ROOT / "data" / "xianzhi.db"
CUR_IMG_DIR = ROOT / "data" / "missing_chars"
OUT_JSON = TOOL_DIR / "audit_data.json"

IMG_PAT = re.compile(r"⟦img:([^⟧]+)⟧")


def extract_orig_images() -> None:
    ORIG_IMG_DIR.mkdir(parents=True, exist_ok=True)
    if any(ORIG_IMG_DIR.iterdir()):
        return
    for zname in ("missing_chars.zip", "missing_chars_sx.zip"):
        zp = ORIG_DIR / zname
        if not zp.exists():
            continue
        with zipfile.ZipFile(zp) as zf:
            for info in zf.infolist():
                if info.is_dir():
                    continue
                base = os.path.basename(info.filename)
                if not base:
                    continue
                out_p = ORIG_IMG_DIR / base
                if not out_p.exists():
                    out_p.write_bytes(zf.read(info))


def load_articles(db_path: Path) -> dict[int, tuple[str, str, str]]:
    conn = sqlite3.connect(str(db_path))
    blks = {b: zlib.decompress(d) for b, d in conn.execute("SELECT blk, data FROM blocks")}
    arts = {}
    for aid, book, title, blk, off, nb in conn.execute(
        "SELECT id, book, title, blk, off, nb FROM arts"
    ):
        txt = blks[blk][off : off + nb].decode("utf-8")
        arts[aid] = (book, title, txt)
    conn.close()
    return arts


def main() -> None:
    extract_orig_images()
    print(f"Extracted original images: {len(list(ORIG_IMG_DIR.iterdir()))}")

    orig_arts = load_articles(ORIG_DB)
    cur_arts = load_articles(CUR_DB)

    # Track per-filename replacement and contexts
    # file -> Counter(replacement) and sample contexts
    file_repls: dict[str, dict[str, int]] = defaultdict(lambda: defaultdict(int))
    file_ctxs: dict[str, list[str]] = defaultdict(list)

    for aid, (book, title, orig_txt) in orig_arts.items():
        if "⟦img:" not in orig_txt:
            continue
        cur_entry = cur_arts.get(aid)
        if not cur_entry:
            continue
        cur_txt = cur_entry[2]
        if orig_txt == cur_txt:
            continue

        # Find spans where ⟦img:FN⟧ existed in orig_txt and was replaced in cur_txt
        # Use SequenceMatcher on lines first for speed, then char-level on changed lines
        orig_lines = orig_txt.splitlines()
        cur_lines = cur_txt.splitlines()
        if len(orig_lines) != len(cur_lines):
            pairs = [(orig_txt, cur_txt)]
        else:
            pairs = [(ol, cl) for ol, cl in zip(orig_lines, cur_lines) if ol != cl and "⟦img:" in ol]

        for ol, cl in pairs:
            sm = difflib.SequenceMatcher(None, ol, cl, autojunk=False)
            for tag, i1, i2, j1, j2 in sm.get_opcodes():
                if tag not in ("replace", "delete"):
                    continue
                old_seg = ol[i1:i2]
                new_seg = cl[j1:j2]
                imgs = IMG_PAT.findall(old_seg)
                if not imgs:
                    continue
                # If a single ⟦img:FN⟧ was replaced, exact match
                if len(imgs) == 1 and old_seg == f"⟦img:{imgs[0]}⟧":
                    fn = imgs[0]
                    file_repls[fn][new_seg] += 1
                    if len(file_ctxs[fn]) < 3:
                        s = max(0, j1 - 18)
                        e = min(len(cl), j2 + 22)
                        snip = f"[{book}/{title}] {cl[s:j1]}【{new_seg}】{cl[j2:e]}"
                        file_ctxs[fn].append(snip)
                else:
                    # Multiple adjacent imgs replaced together (e.g. 6 smudge GIFs or split-radical pair)
                    # Record each img with the combined replacement if single char or empty
                    if new_seg == "":
                        for fn in imgs:
                            file_repls[fn][""] += 1
                            if len(file_ctxs[fn]) < 2:
                                s = max(0, j1 - 18)
                                e = min(len(cl), j2 + 22)
                                file_ctxs[fn].append(f"[{book}/{title}] {cl[s:j1]}【(删)】{cl[j2:e]}")
                    else:
                        # Map first img (or each unique img) to the replacement
                        for fn in imgs:
                            file_repls[fn][new_seg] += 1
                            if len(file_ctxs[fn]) < 2:
                                s = max(0, j1 - 18)
                                e = min(len(cl), j2 + 22)
                                file_ctxs[fn].append(f"[{book}/{title}] {cl[s:j1]}【{new_seg}】{cl[j2:e]}")

    # Group by (md5_of_original_image, replacement) so identical glyphs with same replacement are 1 card
    groups: dict[tuple[str, str], dict] = {}
    for fn, rcounts in file_repls.items():
        # Pick primary replacement for this file
        rep = max(rcounts.items(), key=lambda x: x[1])[0]
        occ = sum(rcounts.values())
        img_p = ORIG_IMG_DIR / fn
        if img_p.exists():
            md5 = hashlib.md5(img_p.read_bytes()).hexdigest()[:12]
        else:
            md5 = hashlib.md5(fn.encode()).hexdigest()[:12]
        gkey = (md5, rep)
        if gkey not in groups:
            groups[gkey] = {
                "id": f"{md5}_{hashlib.md5(rep.encode()).hexdigest()[:6]}",
                "md5": md5,
                "replacement": rep,
                "files": [],
                "occurrences": 0,
                "contexts": [],
            }
        g = groups[gkey]
        g["files"].append(fn)
        g["occurrences"] += occ
        for c in file_ctxs[fn]:
            if len(g["contexts"]) < 3 and c not in g["contexts"]:
                g["contexts"].append(c)

    items = list(groups.values())
    # Sort: single Hanzi first (by codepoint desc so newest/rarest CJK Ext-B..H appear first for quick audit!), then multi/other
    def sort_key(it):
        rep = it["replacement"]
        chars = list(rep)
        is_single = len(chars) == 1 and ord(chars[0]) >= 0x3000
        cp = ord(chars[0]) if chars else 0
        return (0 if is_single else 1, -cp, -it["occurrences"])

    items.sort(key=sort_key)

    out = {
        "meta": {
            "total_groups": len(items),
            "total_files": sum(len(x["files"]) for x in items),
            "total_occurrences": sum(x["occurrences"] for x in items),
        },
        "items": items,
    }
    OUT_JSON.write_text(json.dumps(out, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"Wrote {OUT_JSON}: {out['meta']}")


if __name__ == "__main__":
    main()
