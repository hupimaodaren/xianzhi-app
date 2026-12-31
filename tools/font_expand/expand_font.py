#!/usr/bin/env python3
"""从 Plangothic P1/P2 和 BabelStoneHan 抽取缺失码位并合并进 app/shared/.../xianzhi_cjk.ttf。"""

import sys
import tempfile
from pathlib import Path
from fontTools.merge import Merger
from fontTools.subset import Options, Subsetter
from fontTools.ttLib import TTFont
from fontTools.ttLib.scaleUpem import scale_upem

TOOL_DIR = Path(__file__).resolve().parent
ROOT = TOOL_DIR.parents[1]
FONT_PATH = ROOT / "app" / "shared" / "src" / "commonMain" / "resources" / "fonts" / "xianzhi_cjk.ttf"
SOURCE_FONTS = [
    ("NotoSans", TOOL_DIR / "NotoSans-Regular.ttf"),
    ("P1", TOOL_DIR / "PlangothicP1-Regular.ttf"),
    ("P2", TOOL_DIR / "PlangothicP2-Regular.ttf"),
    ("BSH", TOOL_DIR / "BabelStoneHan.ttf"),
]


def expand_font(extra_chars: str) -> set:
    base = TTFont(str(FONT_PATH))
    base_cmap = set(base.getBestCmap().keys())
    base_upem = base["head"].unitsPerEm
    base.close()

    wanted = {ord(ch) for ch in extra_chars if ord(ch) >= 0x00A0} - base_cmap
    if not wanted:
        print("All requested codepoints already in xianzhi_cjk.ttf!")
        return base_cmap

    remaining = set(wanted)
    plan = []
    for label, path in SOURCE_FONTS:
        if not remaining or not path.exists():
            continue
        tt = TTFont(str(path))
        cmap = set(tt.getBestCmap().keys())
        tt.close()
        hits = sorted(remaining & cmap)
        if hits:
            plan.append((label, path, hits))
            remaining -= set(hits)

    not_found = sorted(remaining)
    print(f"Base cmap: {len(base_cmap)} (upem={base_upem})")
    summary = ", ".join(f"{lbl}: {len(cps)}" for lbl, _, cps in plan) or "none"
    print(f"Adding ({summary}), unavailable: {[f'U+{c:04X}' for c in not_found]}")

    if not plan:
        return base_cmap

    with tempfile.TemporaryDirectory() as tmp:
        tmp_dir = Path(tmp)
        merge_inputs = [str(FONT_PATH)]
        added_all = []

        for label, path, cps in plan:
            tt = TTFont(str(path))
            opts = Options()
            opts.layout_features = ["*"]
            opts.glyph_names = False
            opts.notdef_outline = True
            opts.drop_tables += ["GPOS", "GSUB", "GDEF", "DSIG", "vmtx", "vhea", "VORG"]
            sub = Subsetter(options=opts)
            sub.populate(unicodes=cps)
            sub.subset(tt)
            if tt["head"].unitsPerEm != base_upem:
                scale_upem(tt, base_upem)
            out_path = tmp_dir / f"{label.lower()}_sub.ttf"
            tt.save(str(out_path))
            tt.close()
            merge_inputs.append(str(out_path))
            added_all.extend(cps)

        # Backup original before overwriting
        bak = TOOL_DIR / "xianzhi_cjk.ttf.bak"
        if not bak.exists():
            bak.write_bytes(FONT_PATH.read_bytes())

        merger = Merger()
        merged = merger.merge(merge_inputs)
        out_tmp = tmp_dir / "merged.ttf"
        merged.save(str(out_tmp))
        merged.close()

        # Verify merged font
        check = TTFont(str(out_tmp))
        new_cmap = set(check.getBestCmap().keys())
        check.close()
        assert base_cmap.issubset(new_cmap), "Merged font lost base codepoints!"
        assert set(added_all).issubset(new_cmap), "Merged font missing newly added codepoints!"

        old_kb = FONT_PATH.stat().st_size / 1024
        FONT_PATH.write_bytes(out_tmp.read_bytes())
        new_kb = FONT_PATH.stat().st_size / 1024
        print(f"Expanded xianzhi_cjk.ttf: {len(base_cmap)} -> {len(new_cmap)} codepoints ({old_kb:.1f} KB -> {new_kb:.1f} KB)")
        return new_cmap


if __name__ == "__main__":
    chars = "".join(sys.argv[1:])
    expand_font(chars)
