#!/usr/bin/env python3
"""西安志 missing_chars 人工标注本地服务（仅监听 127.0.0.1）。"""

import argparse
import json
import mimetypes
import os
import urllib.parse
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

TOOL_DIR = Path(__file__).resolve().parent
ROOT = TOOL_DIR.parents[1]
MISSING_DIR = ROOT / "data" / "missing_chars"
FONT_FILE = ROOT / "app" / "shared" / "src" / "commonMain" / "resources" / "fonts" / "xianzhi_cjk.ttf"
INDEX_JSON = TOOL_DIR / "index_data.json"
ANNOTATIONS_JSON = TOOL_DIR / "annotations.json"
INDEX_HTML = TOOL_DIR / "index.html"
AUDIT_HTML = TOOL_DIR / "audit.html"
AUDIT_DATA_JSON = TOOL_DIR / "audit_data.json"
AUDIT_FEEDBACK_JSON = TOOL_DIR / "audit_feedback.json"
AUDIT_IMG_DIR = TOOL_DIR / "audit_orig" / "imgs"


def load_json_file(path: Path) -> dict:
    if path.exists():
        try:
            return json.loads(path.read_text(encoding="utf-8"))
        except Exception:
            return {}
    return {}


def save_json_file(path: Path, data: dict) -> None:
    tmp = path.with_suffix(".json.tmp")
    tmp.write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding="utf-8")
    os.replace(tmp, path)


def load_annotations() -> dict:
    return load_json_file(ANNOTATIONS_JSON)


def save_annotations(data: dict) -> None:
    save_json_file(ANNOTATIONS_JSON, data)


class Handler(BaseHTTPRequestHandler):
    def log_message(self, fmt, *args):
        pass

    def _send_json(self, obj, status=200):
        raw = json.dumps(obj, ensure_ascii=False).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(raw)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(raw)

    def do_GET(self):
        parsed = urllib.parse.urlparse(self.path)
        path = parsed.path

        if path in ("/", "/index.html"):
            raw = INDEX_HTML.read_bytes()
            self.send_response(200)
            self.send_header("Content-Type", "text/html; charset=utf-8")
            self.send_header("Content-Length", str(len(raw)))
            self.end_headers()
            self.wfile.write(raw)
            return

        if path in ("/audit", "/audit.html"):
            if not AUDIT_HTML.exists():
                self.send_error(404)
                return
            raw = AUDIT_HTML.read_bytes()
            self.send_response(200)
            self.send_header("Content-Type", "text/html; charset=utf-8")
            self.send_header("Content-Length", str(len(raw)))
            self.end_headers()
            self.wfile.write(raw)
            return

        if path == "/font/xianzhi_cjk.ttf":
            if not FONT_FILE.exists():
                self.send_error(404)
                return
            raw = FONT_FILE.read_bytes()
            self.send_response(200)
            self.send_header("Content-Type", "font/ttf")
            self.send_header("Content-Length", str(len(raw)))
            self.send_header("Cache-Control", "no-store")
            self.end_headers()
            self.wfile.write(raw)
            return

        if path == "/api/audit_data":
            audit_data = load_json_file(AUDIT_DATA_JSON)
            self._send_json(
                {
                    "meta": audit_data.get("meta", {}),
                    "items": audit_data.get("items", []),
                    "feedback": load_json_file(AUDIT_FEEDBACK_JSON),
                }
            )
            return

        if path == "/api/audit_export":
            audit_data = load_json_file(AUDIT_DATA_JSON)
            fb = load_json_file(AUDIT_FEEDBACK_JSON)
            flagged = []
            for item in audit_data.get("items", []):
                entry = fb.get(item["id"])
                if entry and entry.get("wrong"):
                    flagged.append(
                        {
                            "id": item["id"],
                            "files": item["files"],
                            "old_replacement": item["replacement"],
                            "note": (entry.get("note") or "").strip(),
                            "occurrences": item["occurrences"],
                            "sample": item["contexts"][0] if item.get("contexts") else "",
                        }
                    )
            export_obj = {
                "flagged_count": len(flagged),
                "flagged_items": flagged,
            }
            raw = json.dumps(export_obj, ensure_ascii=False, indent=2).encode("utf-8")
            self.send_response(200)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header(
                "Content-Disposition", 'attachment; filename="audit_corrections.json"'
            )
            self.send_header("Content-Length", str(len(raw)))
            self.end_headers()
            self.wfile.write(raw)
            return

        if path.startswith("/audit_img/"):
            fn = urllib.parse.unquote(path[11:])
            if "/" in fn or "\\" in fn or ".." in fn:
                self.send_error(403)
                return
            img_path = AUDIT_IMG_DIR / fn
            if not img_path.is_file():
                img_path = MISSING_DIR / fn
            if not img_path.is_file():
                self.send_error(404)
                return
            raw = img_path.read_bytes()
            ctype, _ = mimetypes.guess_type(str(img_path))
            self.send_response(200)
            self.send_header("Content-Type", ctype or "application/octet-stream")
            self.send_header("Content-Length", str(len(raw)))
            self.send_header("Cache-Control", "public, max-age=86400")
            self.end_headers()
            self.wfile.write(raw)
            return

        if path == "/api/data":
            index_data = json.loads(INDEX_JSON.read_text(encoding="utf-8"))
            self._send_json(
                {
                    "meta": {
                        "total_files": index_data["total_files"],
                        "total_groups": index_data["total_groups"],
                        "total_occurrences": index_data["total_occurrences"],
                        "annotations_path": str(ANNOTATIONS_JSON),
                    },
                    "items": index_data["items"],
                    "annotations": load_annotations(),
                }
            )
            return

        if path == "/api/export":
            index_data = json.loads(INDEX_JSON.read_text(encoding="utf-8"))
            anns = load_annotations()
            file_map = {}
            keep_files = []
            for item in index_data["items"]:
                a = anns.get(item["hash"])
                if not a:
                    continue
                if a.get("status") == "keep":
                    keep_files.extend(item["files"])
                elif a.get("text"):
                    for fn in item["files"]:
                        file_map[fn] = a["text"]
            export_obj = {
                "file_to_text": file_map,
                "keep_images": keep_files,
                "groups": anns,
            }
            raw = json.dumps(export_obj, ensure_ascii=False, indent=2).encode("utf-8")
            self.send_response(200)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header(
                "Content-Disposition", 'attachment; filename="missing_chars_annotations.json"'
            )
            self.send_header("Content-Length", str(len(raw)))
            self.end_headers()
            self.wfile.write(raw)
            return

        if path.startswith("/img/"):
            fn = urllib.parse.unquote(path[5:])
            if "/" in fn or "\\" in fn or ".." in fn:
                self.send_error(403)
                return
            img_path = MISSING_DIR / fn
            if not img_path.is_file():
                self.send_error(404)
                return
            raw = img_path.read_bytes()
            ctype, _ = mimetypes.guess_type(str(img_path))
            self.send_response(200)
            self.send_header("Content-Type", ctype or "application/octet-stream")
            self.send_header("Content-Length", str(len(raw)))
            self.send_header("Cache-Control", "public, max-age=86400")
            self.end_headers()
            self.wfile.write(raw)
            return

        self.send_error(404)

    def do_POST(self):
        parsed = urllib.parse.urlparse(self.path)
        length = int(self.headers.get("Content-Length", "0"))
        body = json.loads(self.rfile.read(length).decode("utf-8"))

        if parsed.path == "/api/audit_save":
            fb = load_json_file(AUDIT_FEEDBACK_JSON)
            item_id = body.get("id")
            if item_id:
                wrong = bool(body.get("wrong"))
                note = (body.get("note") or "").strip()
                if not wrong and not note:
                    fb.pop(item_id, None)
                else:
                    fb[item_id] = {"wrong": wrong, "note": note}
                save_json_file(AUDIT_FEEDBACK_JSON, fb)
                self._send_json({"ok": True, "flagged": sum(1 for v in fb.values() if v.get("wrong"))})
                return
            self._send_json({"ok": False, "error": "missing id"}, status=400)
            return

        if parsed.path != "/api/save":
            self.send_error(404)
            return
        anns = load_annotations()

        h = body.get("hash")
        if h:
            text = (body.get("text") or "").strip()
            status = body.get("status") or ("text" if text else "")
            if not status:
                anns.pop(h, None)
            else:
                anns[h] = {"text": text, "status": status}
            save_annotations(anns)
            self._send_json({"ok": True, "saved_groups": len(anns)})
            return

        if isinstance(body.get("annotations"), dict):
            save_annotations(body["annotations"])
            self._send_json({"ok": True, "saved_groups": len(body["annotations"])})
            return

        self._send_json({"ok": False, "error": "invalid payload"}, status=400)


def main():
    parser = argparse.ArgumentParser(description="西安志 missing_chars 标注工具")
    parser.add_argument("--port", type=int, default=8788)
    args = parser.parse_args()

    if not INDEX_JSON.exists():
        import build_index

        build_index.main()

    server = ThreadingHTTPServer(("127.0.0.1", args.port), Handler)
    print(f"Missing Chars Review Tool running at http://127.0.0.1:{args.port}/")
    print(f"Annotations auto-saved to: {ANNOTATIONS_JSON}")
    server.serve_forever()


if __name__ == "__main__":
    main()
