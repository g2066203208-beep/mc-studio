#!/usr/bin/env python3
"""Read-only audit of top-level mod JARs, embedded libraries and a proven client log."""
from __future__ import annotations
import argparse
from collections import defaultdict, Counter
from concurrent.futures import ThreadPoolExecutor
import hashlib
import io
import json
from pathlib import Path
import re
import time
import tomllib
import urllib.error
import urllib.request
from urllib.parse import quote
import zipfile


def digest(data):
    return {a: hashlib.new(a, data).hexdigest() for a in ("sha256", "sha1", "sha512")}


def read_manifest(jar):
    if "META-INF/MANIFEST.MF" not in jar.namelist():
        return {}
    raw = jar.read("META-INF/MANIFEST.MF").decode(errors="replace").replace("\r\n", "\n")
    raw = re.sub(r"\n ", "", raw)
    return dict(line.split(": ", 1) for line in raw.split("\n\n", 1)[0].splitlines() if ": " in line)


def inspect(data, path, depth=0):
    obj = {"file_name": path, "size_bytes": len(data), **digest(data),
           "mods": [], "embedded_jars": []}
    if depth > 16:
        raise ValueError(f"Excessive nested JAR depth: {path}")
    with zipfile.ZipFile(io.BytesIO(data)) as jar:
        names = set(jar.namelist())
        m = read_manifest(jar)
        md = next((name for name in ("META-INF/neoforge.mods.toml", "META-INF/mods.toml") if name in names), None)
        if md:
            v = tomllib.loads(jar.read(md).decode("utf-8-sig"))
            obj["loader"] = v.get("modLoader")
            obj["license"] = v.get("license")
            for mod in v.get("mods", []):
                mi = mod["modId"]
                ver = mod.get("version")
                if ver == "${file.jarVersion}":
                    ver = m.get("Implementation-Version", ver)
                obj["mods"].append({
                    "id": mi, "name": mod.get("displayName", mi), "version": ver,
                    "homepage": mod.get("displayURL"),
                    "dependencies": v.get("dependencies", {}).get(mi, []),
                })
        elif "fabric.mod.json" in names:
            v = json.loads(jar.read("fabric.mod.json"))
            obj["loader"] = "fabric"
            obj["license"] = v.get("license")
            obj["mods"].append({
                "id": v["id"], "name": v.get("name", v["id"]), "version": v.get("version"),
                "homepage": v.get("contact", {}).get("homepage"),
                "dependencies": [
                    {"modId": k, "versionRange": ver, "type": rel}
                    for rel in ("depends", "recommends", "suggests", "conflicts", "breaks")
                    for k, ver in v.get(rel, {}).items()
                ],
            })
        elif "quilt.mod.json" in names:
            v = json.loads(jar.read("quilt.mod.json"))["quilt_loader"]
            info = v.get("metadata", {})
            obj["loader"] = "quilt"
            obj["license"] = info.get("license")
            obj["mods"].append({"id": v["id"], "name": info.get("name", v["id"]),
                                "version": v.get("version"), "homepage": info.get("contact", {}).get("homepage"),
                                "dependencies": v.get("depends", [])})
        if not obj["mods"]:
            obj["library_name"] = m.get("Implementation-Title") or m.get("Automatic-Module-Name") or Path(path).stem
            obj["library_version"] = m.get("Implementation-Version") or m.get("Specification-Version")
        jj = {n["path"]: n for n in json.loads(jar.read("META-INF/jarjar/metadata.json")).get("jars", [])
              if n.get("path")} if "META-INF/jarjar/metadata.json" in names else {}
        for entry in sorted(n for n in names if n.lower().endswith(".jar")):
            sub = inspect(jar.read(entry), entry, depth + 1)
            if entry in jj:
                sub["jarjar"] = jj[entry]
            obj["embedded_jars"].append(sub)
    return obj


def runtime(log, providers, expected_world):
    records = []
    in_list = False
    for text in log.splitlines():
        if "Mod List:" in text:
            if records:
                break
            in_list = True
            continue
        if not in_list:
            continue
        if text.startswith("["):
            if records:
                break
            continue
        m = re.fullmatch(r"\s+(.+) (\S+) \(([a-z0-9_]+)\)\s*", text)
        if m:
            name, version, mod_id = m.groups()
            rows = providers.get(mod_id, [])
            if mod_id in ("minecraft", "neoforge"):
                rows = [{"type": "platform", "version": version}]
            elif mod_id == "aeroprobe":
                rows = [{"type": "gradle_project_sources", "version": version}]
            records.append({"id": mod_id, "name": name, "version": version, "providers": rows})
    loaded_world = re.search(r"--quickPlaySingleplayer[,]?\s+" + re.escape(expected_world) + r"\b", log) is not None
    entered = loaded_world and "logged in with entity id" in log and ("joined the game" in log or "加入了游戏" in log)
    if not entered or not records:
        raise ValueError("Must provide successful launch evidence for the expected original singleplayer world")
    lookup = {v["id"]: v["version"] for v in records}
    return {"entered_world": entered, "world": expected_world, "minecraft_version": lookup.get("minecraft"),
            "neoforge_version": lookup.get("neoforge"), "mod_count": len(records), "mod_ids_unresolved":
                [m["id"] for m in records if not m["providers"]]}, records


def source_index(files):
    index = {}
    def walk(x):
        if isinstance(x, list):
            for value in x:
                walk(value)
        elif isinstance(x, dict):
            h = x.get("hashes", {})
            url = x.get("url") or (x["downloads"][0] if isinstance(x.get("downloads"), list) and x["downloads"] else None)
            if url and h.get("sha1"):
                index[h["sha1"]] = {"url": url, "hashes": h}
            if url and x.get("sha512") and x.get("name") in CURSEFORGE_FILES:
                info = curseforge_candidate(x["name"])
                if url in info["candidate_urls"]:
                    index[x["sha512"]] = {"url": url, "hashes": {"sha512": x["sha512"]},
                                          "official_page": info["official_page"],
                                          "upstream_record": info["upstream_record"]}
            for value in x.values():
                walk(value)
    for file in files:
        walk(json.loads(file.read_text()))
    return index


def http_json(url, body=None):
    req = urllib.request.Request(url, data=body, headers={
        "User-Agent": "MC-Studio-Instance-Audit/1.0",
        "Accept": "application/json", "Content-Type": "application/json",
    })
    with urllib.request.urlopen(req, timeout=12) as result:
        return json.load(result)



# These exact files appear on the publisher's own file pages. Candidate
# downloads still must be checked against the locally measured SHA-256.
CURSEFORGE_FILES = {
    "let_it_walk-1.0.0.jar": ("let-it-walk", 1780503, 9867986),
    "sablelife-neoforge-1.21.1-v0.1.450.jar": ("sable-life", 1777721, 9716156),
}


def curseforge_candidate(file_name):
    info = CURSEFORGE_FILES.get(file_name)
    if not info:
        return {}
    slug, project, fid = info
    name = quote(file_name, safe="-.")
    page = f"https://www.curseforge.com/minecraft/mc-mods/{slug}"
    return {
        "official_page": f"{page}/files/{fid}",
        "candidate_urls": [
            f"https://edge.forgecdn.net/files/{fid // 1000}/{fid % 1000:03d}/{name}",
            f"https://mediafilez.forgecdn.net/files/{fid // 1000}/{fid % 1000:03d}/{name}",
            f"{page}/download/{fid}/file",
        ],
        "upstream_record": {"provider": "CurseForge", "project_id": project, "file_id": fid},
    }


def resolve_file(obj, index, online):
    def exact(known, remote_version=None):
        file = next((x for x in known if
                     x.get("hashes", {}).get("sha1") == obj["sha1"] and
                     x.get("hashes", {}).get("sha512") == obj["sha512"]), None)
        if file:
            return {"status": "verified", "url": file["url"], "verification": "publisher_sha1_sha512_exact_match",
                    "upstream_record": remote_version}
        return None
    if online:
        try:
            v = http_json(f"https://api.modrinth.com/v2/version_file/{obj['sha1']}?algorithm=sha1")
            match = exact(v["files"], {"provider": "Modrinth", "id": v["id"], "project_id": v["project_id"],
                                      "version": v["version_number"], "dependencies": v.get("dependencies", [])})
            if match:
                return match
        except urllib.error.HTTPError as e:
            if e.code not in (404, 410):
                time.sleep(.25)
        except (OSError, ValueError, KeyError):
            pass
    match = exact([index[obj["sha1"]]] if obj["sha1"] in index else [], {"provider": "original installation lock"})
    if match:
        return match
    pin = index.get(obj["sha512"], {})
    if pin.get("hashes", {}).get("sha512") == obj["sha512"]:
        return {"status": "verified", "url": pin["url"],
                "verification": "original_publisher_download_receipt_sha512_exact_match",
                "official_page": pin["official_page"], "upstream_record": pin["upstream_record"],
                "current_redownload": "not_confirmed", "required_install_check": "sha256"}
    return {"status": "unverified", "url": None, "verification": None,
            "upstream_homepages": sorted({m["homepage"] for m in obj["mods"] if m.get("homepage")}),
            **curseforge_candidate(obj["file_name"]),
            "required_action": "Obtain exact original bytes from the author or provide the SHA-256-matching original JAR; never substitute a similarly named version."}


def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--mods", type=Path, required=True)
    ap.add_argument("--log", type=Path, required=True)
    ap.add_argument("--expected-world", default="AeroGarage")
    ap.add_argument("--source-index", type=Path, action="append", default=[])
    ap.add_argument("--online", action="store_true")
    ap.add_argument("--output", type=Path, required=True)
    args = ap.parse_args()
    jars = [inspect(p.read_bytes(), p.name) for p in sorted(args.mods.iterdir()) if p.is_file() and p.suffix.lower() == ".jar"]
    if not jars:
        raise ValueError("No top-level JARs found")
    by_id = defaultdict(list)
    def enter(obj, outer, hierarchy=()):
        for m in obj["mods"]:
            by_id[m["id"]].append({"type": "embedded_jar" if hierarchy else "mods_directory",
                                    "file": outer, "embedded_path": list(hierarchy), "version": m["version"]})
        for e in obj["embedded_jars"]:
            enter(e, outer, (*hierarchy,e["file_name"]))
    for obj in jars:
        enter(obj, obj["file_name"])
    env, records = runtime(args.log.read_text(errors="replace"), by_id, args.expected_world)
    index = source_index(args.source_index)
    if args.online:
        try:
            version_bulk = http_json("https://api.modrinth.com/v2/version_files",
                                     json.dumps({"hashes": [x["sha1"] for x in jars], "algorithm": "sha1"}).encode())
            for v in version_bulk.values():
                for f in v.get("files", []):
                    index[f["hashes"]["sha1"]] = {**f, "upstream_record": v}
        except (OSError, ValueError, KeyError):
            pass
    def resolve(obj):
        known = index.get(obj["sha1"], {})
        if known.get("upstream_record") and known.get("hashes", {}).get("sha512") == obj["sha512"]:
            v = known["upstream_record"]
            return {"status": "verified", "url": known["url"],
                    "verification": "publisher_sha1_sha512_exact_match",
                    "upstream_record": {"provider": "Modrinth", "id": v["id"], "project_id": v["project_id"],
                                        "version": v["version_number"], "dependencies": v.get("dependencies", [])}}
        return resolve_file(obj, index, args.online)
    with ThreadPoolExecutor(max_workers=12) as pool:
        for obj, download in zip(jars, pool.map(resolve, jars)):
            obj["download"] = download
    cnt = Counter(j["download"]["status"] for j in jars)
    canonical = {"schema_version": 1, "jar_count": len(jars), "download_status_counts": cnt,
                 "runtime": env, "jars": jars, "runtime_mods": records}
    args.output.write_text(json.dumps(canonical, ensure_ascii=False, indent=2) + "\n")
    print(f"{len(jars)} top-level JARs; {len(records)} runtime Mod IDs; {dict(cnt)}")
    for obj in jars:
        if obj["download"]["status"] != "verified":
            print("UNVERIFIED", obj["file_name"], obj["download"]["upstream_homepages"])

if __name__ == "__main__":
    main()
