#!/usr/bin/env python3
"""Verify the deployed HOLLOW PINES 0.4.0 bytes after the Pages deployment.

Usage: python qa/verify-online-v04.py --commit FULL_40_CHARACTER_COMMIT_SHA

This is a read-only HTTP check. It does not deploy, retry, change proxy settings,
disable TLS verification, or run a browser. A passing result is deployment/byte
evidence only, not visual, gameplay, device-performance, or multiplayer evidence.
"""

from __future__ import annotations

import argparse
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone
import hashlib
from html.parser import HTMLParser
import json
from pathlib import Path
import re
import sys
import urllib.error
import urllib.parse
import urllib.request


BASE = "https://g2066203208-beep.github.io/mc-studio/hollow-pines/"
VERSION = "0.4.0"
SOURCES = (
    "client.js", "render.js", "pixel-pipeline.js", "world3d.js",
    "shared.js", "network.js", "audio.js", "style.css",
)
VENDORS = {
    "vendor/three/three.module.min.js": (20000, "node_modules/three/build/three.module.min.js"),
    "vendor/three/three.core.min.js": (50000, "node_modules/three/build/three.core.min.js"),
    "vendor/three/addons/postprocessing/Pass.js": (1000, "node_modules/three/examples/jsm/postprocessing/Pass.js"),
    "vendor/peerjs.min.js": (20000, "node_modules/peerjs/dist/peerjs.min.js"),
    "vendor/three/LICENSE": (500, "node_modules/three/LICENSE"),
    "vendor/peerjs-LICENSE": (500, "node_modules/peerjs/LICENSE"),
}
MAX_BYTES = 20 * 1024 * 1024


def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def utc_now() -> str:
    return datetime.now(timezone.utc).isoformat()


class IndexParser(HTMLParser):
    def __init__(self) -> None:
        super().__init__()
        self.maps: list[str] = []
        self.scripts: list[dict[str, str | None]] = []
        self.styles: list[str] = []
        self.collecting = False
        self.parts: list[str] = []

    def handle_starttag(self, tag: str, attrs: list[tuple[str, str | None]]) -> None:
        attrs_dict = dict(attrs)
        if tag == "script":
            if attrs_dict.get("type") == "importmap":
                self.collecting, self.parts = True, []
            elif attrs_dict.get("src"):
                self.scripts.append(attrs_dict)
        elif tag == "link" and "stylesheet" in (attrs_dict.get("rel") or "").split():
            self.styles.append(attrs_dict.get("href") or "")

    def handle_data(self, data: str) -> None:
        if self.collecting:
            self.parts.append(data)

    def handle_endtag(self, tag: str) -> None:
        if tag == "script" and self.collecting:
            self.maps.append("".join(self.parts))
            self.collecting = False


def expected_index(source_root: Path, release_id: str) -> bytes:
    """Apply the current build.mjs cache-key transformation to local index.html."""
    html = (source_root / "index.html").read_bytes().decode("utf-8")

    def replace_map(match: re.Match[str]) -> str:
        mapping = json.loads(match.group(2))
        for name in sorted(path.name for path in source_root.glob("*.js")):
            mapping["imports"]["./" + name] = "./" + name + "?v=" + release_id
        return match.group(1) + json.dumps(mapping, ensure_ascii=False, separators=(",", ":")) + match.group(3)

    html, count = re.subn(r'(<script type="importmap">)([\s\S]*?)(</script>)', replace_map, html, count=1)
    if count != 1:
        raise ValueError("Local index.html does not have the build.mjs importmap element")
    html = re.sub(r'src="\./client\.js(?:\?v=[^\"]*)?"', 'src="./client.js?v=' + release_id + '"', html, count=1)
    html = re.sub(r'href="\./style\.css(?:\?v=[^\"]*)?"', 'href="./style.css?v=' + release_id + '"', html, count=1)
    return html.encode("utf-8")


def fetch(relative_url: str, timeout: float) -> tuple[dict, bytes | None]:
    url = urllib.parse.urljoin(BASE, relative_url)
    record = {"path": relative_url, "url": url, "status": None, "final_url": None, "bytes": 0, "sha256": None, "error": None}
    request = urllib.request.Request(url, headers={
        "User-Agent": "mc-studio-online-byte-verifier/0.4.0",
        "Accept": "*/*", "Accept-Encoding": "identity", "Cache-Control": "no-cache",
    })
    try:
        # Default urllib HTTPS handling retains normal certificate/hostname checks
        # and the environment's existing proxy configuration.
        with urllib.request.urlopen(request, timeout=timeout) as response:
            data = response.read(MAX_BYTES + 1)
            record.update(status=response.status, final_url=response.geturl(),
                          content_type=response.headers.get("Content-Type"),
                          etag=response.headers.get("ETag"),
                          last_modified=response.headers.get("Last-Modified"),
                          cache_control=response.headers.get("Cache-Control"))
            if len(data) > MAX_BYTES:
                raise ValueError("Response exceeds the 20 MiB per-resource verification limit")
            record.update(bytes=len(data), sha256=sha256(data))
            if response.status != 200:
                record["error"] = f"Expected HTTP 200, received {response.status}"
            elif not response.geturl().startswith(BASE):
                record["error"] = "Response redirected outside the requested HTTPS game directory"
            return record, data
    except urllib.error.HTTPError as error:
        record.update(status=error.code, final_url=error.geturl(), error=f"HTTPError: {error}")
    except Exception as error:
        record["error"] = f"{type(error).__name__}: {error}"
    return record, None


def verify(commit: str, source_root: Path, timeout: float) -> dict:
    release_id = commit[:12]
    report = {"scope": "Normal-TLS HTTPS deployment, cache-key and byte verification; no browser or gameplay claim",
              "started_at_utc": utc_now(), "base_url": BASE, "expected_commit": commit,
              "expected_version": VERSION, "expected_release_id": release_id,
              "source_root": str(source_root), "requests": [], "checks": [], "errors": []}

    def check(name: str, condition: bool, detail=None) -> None:
        report["checks"].append({"name": name, "passed": bool(condition), "detail": detail})
        if not condition:
            report["errors"].append(name)

    local: dict[str, bytes] = {}
    for name in SOURCES:
        try:
            local[name] = (source_root / name).read_bytes()
        except OSError as error:
            check(f"local source readable: {name}", False, str(error))
    try:
        package = json.loads((source_root / "package.json").read_text(encoding="utf-8"))
        check("local package version", package.get("version") == VERSION, package.get("version"))
        check("local pinned dependencies", package.get("dependencies", {}).get("three") == "0.180.0" and package.get("dependencies", {}).get("peerjs") == "1.5.5", package.get("dependencies"))
        built_index = expected_index(source_root, release_id)
    except Exception as error:
        built_index = None
        check("local build inputs readable", False, f"{type(error).__name__}: {error}")
    report["local_source_sha256"] = {name: sha256(data) for name, data in local.items()}

    # Check both canonical URLs and the exact versioned URLs used by the page.
    paths = ["build-info.json", "index.html", *SOURCES, *VENDORS]
    paths.extend(name + "?v=" + release_id for name in SOURCES)
    with ThreadPoolExecutor(max_workers=5) as executor:
        fetched = list(executor.map(lambda name: fetch(name, timeout), paths))
    contents: dict[str, bytes] = {}
    for (record, data), name in zip(fetched, paths):
        report["requests"].append(record)
        check(f"HTTP resource: {name}", record["status"] == 200 and record["error"] is None and data is not None, record["error"])
        if data is not None:
            contents[name] = data

    try:
        build = json.loads(contents.get("build-info.json", b""))
        report["observed_build_info"] = build
        for key, expected in {"commit": commit, "version": VERSION, "releaseId": release_id, "three": "0.180.0", "peerjs": "1.5.5"}.items():
            check("build-info " + key, build.get(key) == expected, {"expected": expected, "actual": build.get(key)})
        check("build-info includes actual pixel pipeline addon", "postprocessing/Pass.js" in build.get("addons", []), build.get("addons"))
    except Exception as error:
        check("build-info valid JSON", False, f"{type(error).__name__}: {error}")

    index = contents.get("index.html", b"")
    check("index exact local build transformation", built_index is not None and index == built_index,
          {"expected_sha256": sha256(built_index) if built_index is not None else None, "actual_sha256": sha256(index)})
    try:
        parser = IndexParser()
        parser.feed(index.decode("utf-8"))
        check("index has one importmap", len(parser.maps) == 1, len(parser.maps))
        imports = json.loads(parser.maps[0])["imports"] if len(parser.maps) == 1 else {}
        check("Three importmap entry", imports.get("three") == "./vendor/three/three.module.min.js", imports.get("three"))
        check("Three addons importmap prefix", imports.get("three/addons/") == "./vendor/three/addons/", imports.get("three/addons/"))
        for name in SOURCES:
            if name.endswith(".js"):
                target = "./" + name + "?v=" + release_id
                check("importmap cache version: " + name, imports.get("./" + name) == target, imports.get("./" + name))
        check("versioned module entry", any(s.get("src") == "./client.js?v=" + release_id and s.get("type") == "module" for s in parser.scripts), parser.scripts)
        check("versioned stylesheet entry", "./style.css?v=" + release_id in parser.styles, parser.styles)
        check("local PeerJS script entry", any(s.get("src") == "./vendor/peerjs.min.js" for s in parser.scripts), parser.scripts)
    except Exception as error:
        check("index importmap parses", False, f"{type(error).__name__}: {error}")

    for name in SOURCES:
        expected = local.get(name)
        for target in (name, name + "?v=" + release_id):
            actual = contents.get(target)
            check("source bytes match: " + target, expected is not None and actual == expected,
                  {"expected_sha256": sha256(expected) if expected is not None else None,
                   "actual_sha256": sha256(actual) if actual is not None else None})

    for name, (minimum_bytes, dependency_path) in VENDORS.items():
        data = contents.get(name, b"")
        text = data.decode("utf-8", errors="replace")
        check("vendor has non-HTML content: " + name, len(data) >= minimum_bytes and not re.match(r"\s*(?:<!doctype\s+html|<html)", text, re.I), {"bytes": len(data), "minimum": minimum_bytes})
        if "LICENSE" in name:
            check("MIT license text: " + name, "MIT" in text and "Permission is hereby granted" in text)
        elif name.endswith("three.module.min.js"):
            check("Three module loads local core", "three.core.min.js" in text and "WebGLRenderer" in text)
        elif name.endswith("three.core.min.js"):
            check("Three core revision marker", "REVISION" in text and re.search(r"[\"']180[\"']", text) is not None)
        elif name.endswith("Pass.js"):
            check("postprocessing Pass exports", "class Pass" in text and "class FullScreenQuad" in text and "export" in text)
        elif name.endswith("peerjs.min.js"):
            check("PeerJS distribution marker", "Peer" in text)
        candidates = (source_root / name, source_root / dependency_path)
        available = next((path for path in candidates if path.is_file()), None)
        if available:
            expected = available.read_bytes()
            check("vendor matches local pinned copy: " + name, data == expected,
                  {"local_path": str(available), "expected_sha256": sha256(expected), "actual_sha256": sha256(data)})
        else:
            report.setdefault("limitations", []).append(f"{name}: no local vendor/dependency copy; HTTP/content checked and SHA256 recorded, not independently byte-matched to npm")

    report["finished_at_utc"] = utc_now()
    report["passed"] = not report["errors"]
    report["summary"] = {"http_requests": len(paths), "checks": len(report["checks"]), "failed_checks": len(report["errors"]), "source_files": len(SOURCES)}
    return report


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--commit", required=True, help="Exact full 40-character deployed Git commit SHA")
    parser.add_argument("--source-root", type=Path, default=Path(__file__).resolve().parents[1] / "viewer" / "hollow-pines")
    parser.add_argument("--output", type=Path, help="JSON evidence path (default: qa/online-v04-COMMIT12.json)")
    parser.add_argument("--timeout", type=float, default=25, help="Per HTTP request timeout in seconds; no automatic retries")
    args = parser.parse_args(argv)
    if not re.fullmatch(r"[0-9a-fA-F]{40}", args.commit):
        parser.error("--commit must be the full 40-character hexadecimal deployed commit SHA")
    if args.timeout <= 0:
        parser.error("--timeout must be positive")
    commit = args.commit.lower()
    output = args.output or Path(__file__).resolve().parent / ("online-v04-" + commit[:12] + ".json")
    try:
        report = verify(commit, args.source_root.resolve(), args.timeout)
    except Exception as error:
        report = {"passed": False, "expected_commit": commit, "base_url": BASE,
                  "finished_at_utc": utc_now(), "errors": [f"Verifier exception: {type(error).__name__}: {error}"]}
    encoded = json.dumps(report, ensure_ascii=False, indent=2) + "\n"
    try:
        output.parent.mkdir(parents=True, exist_ok=True)
        output.write_text(encoded, encoding="utf-8")
    except OSError as error:
        print(encoded, end="")
        print(f"Could not persist JSON evidence: {error}", file=sys.stderr)
        return 2
    print(encoded, end="")
    print(f"Evidence: {output.resolve()}", file=sys.stderr)
    return 0 if report["passed"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
