#!/usr/bin/env python3
"""Read-only GitHub planning and isolated Pages assembly. Never deploys.

All authenticated HTTP is delegated to the official `gh api` command. GH_TOKEN
is inherited by gh, never put in argv, printed, or written into evidence.
"""
from __future__ import annotations
import argparse
import base64
from datetime import datetime, timezone
import hashlib
import json
import os
from pathlib import Path, PurePosixPath
import re
import shutil
import stat
import subprocess
import tarfile
import zipfile

REPOSITORY = "g2066203208-beep/mc-studio"
WORKFLOW = ".github/workflows/deploy-viewer.yml"
# Filled by the integrating reviewer AFTER finalizing the workflow bytes.
# Only this exact Git blob may bootstrap the existing deployment workflow.
BOOTSTRAP_WORKFLOW_BLOB_SHA = "438bb7a27250bf9c7abc1dcbc08bbdd702711920"
PREFLIGHT = ".github/workflows/hollow-pines-preflight.yml"
BOOTSTRAP_PREFLIGHT_BLOB_SHA = "847624401bebf5a7c97e7d9e80b5de5c912cf63a"
GAME = "viewer/hollow-pines"
DOC_FILES = {"docs/HOLLOW_PINES_PROGRESS.md", "docs/HANDOFF.md"}
DOC_TREES = {"docs/hollow-pines-evidence"}
MUTABLE_TEST_OUTPUTS = {"tests/client-demo-result.json"}
MAX_BYTES = 12 * 1024**3
MAX_MEMBERS = 250000
HEX40 = re.compile(r"^[0-9a-f]{40}$")


class SafetyError(RuntimeError):
    pass


def need(condition, message):
    if not condition:
        raise SafetyError(message)


def sha256(data):
    return hashlib.sha256(data).hexdigest()


def file_hash(path):
    h = hashlib.sha256()
    with Path(path).open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024**2), b""):
            h.update(chunk)
    return h.hexdigest()


def write_json(path, value):
    Path(path).parent.mkdir(parents=True, exist_ok=True)
    Path(path).write_text(json.dumps(value, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def read_json(path):
    return json.loads(Path(path).read_text(encoding="utf-8"))


def timestamp(value):
    need(isinstance(value, str), "Missing GitHub timestamp")
    try:
        parsed = datetime.fromisoformat(value.replace("Z", "+00:00"))
    except ValueError:
        raise SafetyError("Invalid GitHub timestamp") from None
    need(parsed.tzinfo is not None, "GitHub timestamp has no timezone")
    return parsed


def safe_path(name):
    need(isinstance(name, str) and name and "\\" not in name and not any(ord(c) < 32 for c in name), "Unsafe path characters")
    p = PurePosixPath(name)
    need(not p.is_absolute() and ".." not in p.parts, "Unsafe path: " + name)
    return str(p)


class GitHub:
    def __init__(self, repository):
        need(repository == REPOSITORY, "Repository is outside this release scope")
        self.repository = repository
        self.prefix = "repos/" + repository + "/"

    def _run(self, endpoint, output=None):
        need(os.environ.get("GH_TOKEN"), "GH_TOKEN is required for official gh api")
        need(endpoint.startswith(self.prefix), "Unexpected GitHub endpoint")
        args = ["gh", "api", "--method", "GET", endpoint]
        try:
            result = subprocess.run(args, stdout=output or subprocess.PIPE, stderr=subprocess.PIPE, timeout=180 if output else 60, check=False)
        except (OSError, subprocess.TimeoutExpired) as error:
            raise SafetyError("gh api transport unavailable: " + type(error).__name__) from None
        need(result.returncode == 0, "gh api request failed: " + endpoint.split("?")[0])
        return result.stdout

    def get(self, endpoint):
        try:
            return json.loads(self._run(self.prefix + endpoint))
        except (ValueError, UnicodeError):
            raise SafetyError("GitHub returned invalid JSON") from None

    def pages(self, endpoint, key):
        separator = "&" if "?" in endpoint else "?"
        expected, received = None, 0
        for page in range(1, 101):
            data = self.get(endpoint + separator + f"per_page=100&page={page}")
            rows = data.get(key)
            need(isinstance(rows, list), "Incomplete paginated GitHub response")
            total = data.get("total_count")
            need(isinstance(total, int) and total >= 0, "Missing pagination total")
            if expected is None:
                expected = total
            need(total == expected, "GitHub pagination changed during inspection")
            received += len(rows)
            need(received <= expected, "GitHub pagination returned excess rows")
            yield from rows
            if len(rows) < 100:
                need(received == expected, "GitHub pagination was truncated")
                return
        raise SafetyError("GitHub pagination safety limit reached; result uncertain")

    def download(self, artifact_id, path):
        with Path(path).open("xb") as output:
            self._run(self.prefix + f"actions/artifacts/{int(artifact_id)}/zip", output)


class Planner:
    def __init__(self, api, bootstrap_pin=None, preflight_pin=None):
        self.api = api
        self.bootstrap_pin = BOOTSTRAP_WORKFLOW_BLOB_SHA if bootstrap_pin is None else bootstrap_pin
        self.preflight_pin = BOOTSTRAP_PREFLIGHT_BLOB_SHA if preflight_pin is None else preflight_pin
        self.trees = {}

    def commit(self, sha):
        need(HEX40.fullmatch(sha), "Invalid full commit SHA")
        value = self.api.get("git/commits/" + sha)
        need(value.get("sha") == sha and HEX40.fullmatch(value.get("tree", {}).get("sha", "")), "Incomplete commit metadata")
        return {"sha": sha, "tree": value["tree"]["sha"]}

    def tree(self, sha):
        if sha not in self.trees:
            value = self.api.get("git/trees/" + sha)
            need(value.get("sha") == sha and value.get("truncated") is False and isinstance(value.get("tree"), list), "Missing or truncated Git tree")
            entries = {}
            for entry in value["tree"]:
                name = safe_path(entry.get("path", ""))
                need(name != "." and "/" not in name and name not in entries, "Expected a complete unique non-recursive tree")
                need(HEX40.fullmatch(entry.get("sha", "")), "Invalid tree object SHA")
                entries[name] = entry
            self.trees[sha] = entries
        return self.trees[sha]

    def game_tree(self, commit):
        root = self.tree(commit["tree"])
        need(root.get("viewer", {}).get("type") == "tree", "Missing viewer subtree")
        viewer = self.tree(root["viewer"]["sha"])
        need(viewer.get("hollow-pines", {}).get("type") == "tree", "Missing game subtree")
        return viewer["hollow-pines"]["sha"]

    def changes(self, before, after):
        allowed, rejected = [], []
        permitted = {GAME, *DOC_FILES, *DOC_TREES, WORKFLOW, PREFLIGHT}

        def entry_key(entry):
            return None if entry is None else (entry["type"], entry["mode"], entry["sha"])

        def visit(old_sha, new_sha, prefix=""):
            if old_sha == new_sha:
                return
            old = self.tree(old_sha) if old_sha else {}
            new = self.tree(new_sha) if new_sha else {}
            for name in sorted(old.keys() | new.keys()):
                a, b = old.get(name), new.get(name)
                if entry_key(a) == entry_key(b):
                    continue
                path = prefix + name
                regular = all(e is None or (e["type"] == "blob" and e["mode"] in ("100644", "100755")) for e in (a, b))
                if path == GAME and b and b["type"] == "tree":
                    allowed.append(path)
                elif path in DOC_FILES and regular:
                    allowed.append(path)
                elif path in DOC_TREES and all(e is None or e["type"] == "tree" for e in (a, b)):
                    allowed.append(path)
                elif path == WORKFLOW and regular and b and HEX40.fullmatch(self.bootstrap_pin or "") and b["sha"] == self.bootstrap_pin:
                    allowed.append(path)
                elif path == PREFLIGHT and regular and b and HEX40.fullmatch(self.preflight_pin or "") and b["sha"] == self.preflight_pin:
                    allowed.append(path)
                elif any(p.startswith(path + "/") for p in permitted) and all(e is None or e["type"] == "tree" for e in (a, b)):
                    visit(a["sha"] if a else None, b["sha"] if b else None, path + "/")
                else:
                    rejected.append(path)
        visit(before["tree"], after["tree"])
        return allowed, rejected

    def deployment_event(self, run):
        jobs = list(self.api.pages(f"actions/runs/{run['id']}/jobs?filter=latest", "jobs"))
        deploy_jobs = [job for job in jobs if job.get("name") == "deploy"]
        need(len(deploy_jobs) <= 1, "Ambiguous deployment job metadata")
        if not deploy_jobs:
            need(run.get("conclusion") in ("failure", "cancelled", "skipped", "timed_out", "action_required"), "Successful run lacks deployment job metadata")
            need(run.get("run_attempt", 1) == 1, "STOP: rerun failed before deployment; previous attempt's published state is uncertain")
            return None
        job = deploy_jobs[0]
        steps = job.get("steps")
        need(isinstance(steps, list), "Incomplete deployment step metadata")
        deployed = [s for s in steps if s.get("name") == "Deploy website"]
        need(len(deployed) <= 1, "Ambiguous Pages deployment step")
        if not deployed:
            need(job.get("conclusion") in ("skipped", "cancelled", "failure"), "Completed deployment job has no known deploy step")
            need(run.get("run_attempt", 1) == 1, "STOP: rerun has no current deployment; previous attempt's published state is uncertain")
            return None
        step = deployed[0]
        if step.get("conclusion") == "skipped":
            need(run.get("run_attempt", 1) == 1, "STOP: rerun skipped deployment; previous attempt's published state is uncertain")
            return None
        need(step.get("status") == "completed" and step.get("conclusion") == "success", "STOP: deployment step result is uncertain or failed")
        completed = timestamp(step.get("completed_at"))
        need(timestamp(run["created_at"]) <= completed <= timestamp(run["updated_at"]), "Deployment timestamp is outside workflow lifetime")
        return {"run": run, "at": completed, "completed_at": step["completed_at"]}

    def route(self, target, run_id):
        need(HEX40.fullmatch(target), "Target must be a complete lowercase commit SHA")
        workflow = self.api.get("actions/workflows/deploy-viewer.yml")
        need(workflow.get("path") == WORKFLOW and workflow.get("state") == "active", "Wrong or inactive Pages workflow")
        current = self.api.get(f"actions/runs/{int(run_id)}")
        need(current.get("workflow_id") == workflow["id"] and current.get("head_sha") == target and current.get("head_branch") == "main", "Current run identity does not match target main workflow")
        need(current.get("repository", {}).get("full_name") == REPOSITORY and current.get("head_repository", {}).get("full_name") == REPOSITORY and current.get("event") == "push", "Wrong current run repository/event")
        need(current.get("status") == "in_progress", "Current run is not active")
        main = self.api.get("git/ref/heads/main")
        need(main.get("object", {}).get("sha") == target, "STOP: target is no longer current main")
        seen = set()
        endpoint = f"actions/workflows/{workflow['id']}/runs?branch=main"
        runs = list(self.api.pages(endpoint, "workflow_runs"))
        for run in runs:
            need(run.get("id") not in seen, "Duplicate workflow run metadata")
            seen.add(run["id"])
            need(run.get("workflow_id") == workflow["id"] and run.get("repository", {}).get("full_name") == REPOSITORY and run.get("head_repository", {}).get("full_name") == REPOSITORY and run.get("head_branch") == "main", "Mismatched baseline run metadata")
            need(HEX40.fullmatch(run.get("head_sha", "")), "Incomplete workflow commit metadata")
            need(timestamp(run.get("created_at")) <= timestamp(run.get("updated_at")), "Workflow timestamp ordering is uncertain")
            if run["id"] == int(run_id):
                continue
            need(run.get("status") == "completed", "STOP: another Pages run is queued or active")
        need(int(run_id) in seen, "Current run absent from complete workflow history")
        # GitHub normally lists created_at, which misses old runs rerun recently.
        # updated_at is only an upper bound: compare actual deployment completion
        # times, and stop reading jobs only once no remaining run can be newer.
        latest = None
        for run in sorted(runs, key=lambda value: timestamp(value["updated_at"]), reverse=True):
            if run["id"] == int(run_id):
                continue
            if latest and timestamp(run["updated_at"]) < latest["at"]:
                break
            event = self.deployment_event(run)
            if event:
                need(not latest or event["at"] != latest["at"], "Ambiguous simultaneous deployment timestamps")
                if latest is None or event["at"] > latest["at"]:
                    latest = event
        need(latest is not None, "No verifiable actual successful Pages deployment baseline")
        base_run = latest["run"]
        need(base_run.get("conclusion") == "success", "STOP: the latest site deployed but its workflow failed afterwards")
        baseline, head = self.commit(base_run["head_sha"]), self.commit(target)
        result = {"schema": 1, "repository": REPOSITORY, "workflow_id": workflow["id"], "target_sha": target, "run_id": int(run_id),
                  "baseline_run_id": base_run["id"], "baseline_attempt": base_run.get("run_attempt", 1), "baseline_deployed_at": latest["completed_at"],
                  "baseline_sha": baseline["sha"], "created_at_utc": datetime.now(timezone.utc).isoformat()}
        if baseline["sha"] == target:
            return {**result, "decision": "skip", "reason": "Target is already the successfully deployed commit"}
        compare = self.api.get(f"compare/{baseline['sha']}...{target}?per_page=1")
        need(compare.get("status") == "ahead" and compare.get("merge_base_commit", {}).get("sha") == baseline["sha"], "STOP: target is old or diverged from deployed baseline")
        allowed, rejected = self.changes(baseline, head)
        if rejected:
            return {**result, "decision": "full", "reason": "Changes outside isolated Hollow scope", "changed_other_paths": rejected}
        if GAME not in allowed:
            return {**result, "decision": "skip", "reason": "No Hollow source change and no other site change"}
        artifacts = [a for a in self.api.pages(f"actions/runs/{base_run['id']}/artifacts", "artifacts") if a.get("name") == "github-pages"]
        need(len(artifacts) <= 1, "Ambiguous Pages artifact")
        if not artifacts or artifacts[0].get("expired") is not False:
            return {**result, "decision": "full", "reason": "Latest deployed artifact unavailable or expired"}
        artifact = artifacts[0]
        need(artifact.get("workflow_run", {}).get("id") == base_run["id"], "Artifact belongs to a different run")
        artifact_run = artifact["workflow_run"]
        need(artifact_run.get("head_sha") == baseline["sha"] and artifact_run.get("head_branch") == "main" and artifact_run.get("repository_id") == artifact_run.get("head_repository_id") and isinstance(artifact_run.get("repository_id"), int), "Artifact source identity is uncertain")
        need(re.fullmatch(r"sha256:[0-9a-f]{64}", artifact.get("digest", "")) is not None and 0 < artifact.get("size_in_bytes", 0) <= MAX_BYTES, "Artifact digest/size metadata unavailable")
        return {**result, "decision": "quick", "changed_allowed_paths": allowed, "game_tree_sha": self.game_tree(head),
                "artifact": {k: artifact[k] for k in ("id", "name", "size_in_bytes", "digest", "expired")}}

    def source_files(self, game_tree):
        files = {}
        def walk(sha, prefix=""):
            for name, entry in self.tree(sha).items():
                path = prefix + name
                if entry["type"] == "tree":
                    walk(entry["sha"], path + "/")
                else:
                    need(entry["type"] == "blob" and entry["mode"] in ("100644", "100755"), "Unsupported source link/submodule")
                    files[path] = entry
        walk(game_tree)
        need({"index.html", "client.js", "render.js", "pixel-pipeline.js", "world3d.js", "shared.js", "network.js", "audio.js", "style.css", "package.json", "package-lock.json", "scripts/build.mjs"}.issubset(files), "Target game source is incomplete")
        return files

    def blob(self, entry):
        value = self.api.get("git/blobs/" + entry["sha"])
        need(value.get("sha") == entry["sha"] and value.get("encoding") == "base64", "Wrong source blob metadata")
        try:
            data = base64.b64decode("".join(value["content"].split()), validate=True)
        except (KeyError, ValueError):
            raise SafetyError("Invalid source blob encoding") from None
        need(len(data) == value.get("size"), "Source blob size mismatch")
        need(hashlib.sha1(b"blob " + str(len(data)).encode() + b"\0" + data).hexdigest() == entry["sha"], "Source Git blob digest mismatch")
        return data


def replay_route(saved, api):
    need(saved.get("schema") == 1 and saved.get("repository") == REPOSITORY and saved.get("decision") == "quick", "Only an isolated quick route may be prepared/verified")
    for env, field in (("GITHUB_SHA", "target_sha"), ("GITHUB_RUN_ID", "run_id")):
        if os.environ.get(env):
            need(str(saved[field]) == os.environ[env], "Saved route does not match current " + env)
    planner = Planner(api)
    fresh = planner.route(saved["target_sha"], saved["run_id"])
    keys = ("schema", "repository", "workflow_id", "target_sha", "run_id", "baseline_run_id", "baseline_attempt", "baseline_deployed_at", "baseline_sha", "decision", "artifact", "game_tree_sha", "changed_allowed_paths")
    need(all(saved.get(k) == fresh.get(k) for k in keys), "STOP: saved route no longer matches official metadata; never switch to full here")
    return planner


def pages_manifest(archive, artifact, destination=None):
    need(Path(archive).stat().st_size == artifact["size_in_bytes"] and file_hash(archive) == artifact["digest"].split(":", 1)[1], "Pages ZIP digest/size mismatch")
    manifest, seen, files, directories, expanded, count = {}, set(), set(), set(), 0, 0
    with zipfile.ZipFile(archive) as zipped:
        zip_seen, payload = set(), []
        for info in zipped.infolist():
            name = safe_path(info.filename)
            need(name not in zip_seen, "Duplicate ZIP path")
            zip_seen.add(name)
            kind = stat.S_IFMT(info.external_attr >> 16)
            need(kind in (0, stat.S_IFREG, stat.S_IFDIR), "ZIP link/special entry rejected")
            if not info.is_dir():
                payload.append(info)
        need(len(payload) == 1 and safe_path(payload[0].filename) == "artifact.tar" and payload[0].file_size <= MAX_BYTES, "Unexpected Pages ZIP layout")
        with zipped.open(payload[0]) as stream, tarfile.open(fileobj=stream, mode="r|*") as tar:
            for item in tar:
                count += 1
                name = safe_path(item.name)
                need(name not in seen, "Duplicate normalized tar path: " + name)
                seen.add(name)
                need(item.isdir() or item.isfile(), "Tar links/devices/special entries rejected")
                parents = {str(p) for p in PurePosixPath(name).parents}
                need(not (parents & files), "Tar ancestor is a file")
                directories.update(parents)
                need(name != "." or item.isdir(), "Tar root is not a directory")
                expanded += item.size if item.isfile() else 0
                need(count <= MAX_MEMBERS and expanded <= MAX_BYTES, "Archive recovery budget exceeded")
                target = Path(destination) / name if destination else None
                if item.isdir():
                    directories.add(name)
                    if target:
                        target.mkdir(parents=True, exist_ok=True)
                    continue
                need(name not in directories, "Tar file replaces an existing directory")
                files.add(name)
                if target:
                    target.parent.mkdir(parents=True, exist_ok=True)
                out = target.open("xb") if target else None
                h, size = hashlib.sha256(), 0
                try:
                    with tar.extractfile(item) as source:
                        for chunk in iter(lambda: source.read(1024**2), b""):
                            h.update(chunk); size += len(chunk)
                            if out:
                                out.write(chunk)
                finally:
                    if out:
                        out.close()
                need(size == item.size, "Truncated tar file")
                if not (name == "hollow-pines" or name.startswith("hollow-pines/")):
                    manifest[name] = {"size": size, "sha256": h.hexdigest()}
    need("index.html" in manifest, "Recovered site lacks root index")
    return manifest


def disk_manifest(root, outside_game=False):
    root = Path(root)
    need(root.is_dir() and not root.is_symlink(), "Invalid site directory")
    result = {}
    for path in sorted(root.rglob("*")):
        name = path.relative_to(root).as_posix()
        mode = path.lstat().st_mode
        need(stat.S_ISREG(mode) or stat.S_ISDIR(mode), "Site symlink/special file rejected")
        if outside_game and (name == "hollow-pines" or name.startswith("hollow-pines/")):
            continue
        if stat.S_ISREG(mode):
            result[name] = {"size": path.stat().st_size, "sha256": file_hash(path)}
    return result


def prepare(saved, staging, api):
    planner = replay_route(saved, api)
    staging = Path(staging)
    need(staging.is_absolute() and not staging.exists(), "Staging must be a NEW absolute path")
    staging.mkdir(parents=True)
    site, recovery = staging / "site", staging / "recovery"
    site.mkdir(); recovery.mkdir()
    archive = recovery / "github-pages.zip"
    api.download(saved["artifact"]["id"], archive)
    baseline = pages_manifest(archive, saved["artifact"], site)
    write_json(staging / "baseline-manifest.json", baseline)
    game = site / "hollow-pines"
    if game.exists():
        need(game.is_dir() and not game.is_symlink(), "Recovered game path is unsafe")
        shutil.rmtree(game)
    game.mkdir()
    source = {}
    for name, entry in planner.source_files(saved["game_tree_sha"]).items():
        data = planner.blob(entry)
        path = game / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(data)
        path.chmod(0o755 if entry["mode"] == "100755" else 0o644)
        source[name] = {"size": len(data), "sha256": sha256(data), "git_sha": entry["sha"]}
    need(disk_manifest(site, True) == baseline, "Non-Hollow bytes changed during source overlay")
    (recovery / "source-index.html").write_bytes((game / "index.html").read_bytes())
    write_json(staging / "route.json", saved)
    write_json(staging / "source-manifest.json", source)
    write_json(staging / "provenance.json", {"stage": "prepared-needs-build-and-runtime-tests", "target_sha": saved["target_sha"], "baseline_sha": saved["baseline_sha"], "baseline_run_id": saved["baseline_run_id"], "artifact": saved["artifact"], "game_tree_sha": saved["game_tree_sha"], "preserved_files": len(baseline)})
    return {"prepared": True, "site": str(site), "preserved_files": len(baseline)}


def built_index(original, names, release):
    def update(match):
        mapping = json.loads(match.group(2))
        for name in sorted(n for n in names if "/" not in n and n.endswith(".js")):
            mapping["imports"]["./" + name] = "./" + name + "?v=" + release
        return match.group(1) + json.dumps(mapping, ensure_ascii=False, separators=(",", ":")) + match.group(3)
    html, count = re.subn(r'(<script type="importmap">)([\s\S]*?)(</script>)', update, original.decode(), count=1)
    need(count == 1, "Source importmap absent")
    html = re.sub(r'src="\./client\.js(?:\?v=[^\"]*)?"', 'src="./client.js?v=' + release + '"', html, count=1)
    html = re.sub(r'href="\./style\.css(?:\?v=[^\"]*)?"', 'href="./style.css?v=' + release + '"', html, count=1)
    return html.encode()


def verify_manifest(saved, staging, api):
    planner = replay_route(saved, api)
    staging = Path(staging)
    site, game = staging / "site", staging / "site/hollow-pines"
    baseline = pages_manifest(staging / "recovery/github-pages.zip", saved["artifact"])
    need(read_json(staging / "baseline-manifest.json") == baseline, "Stored baseline manifest was modified")
    need(disk_manifest(site, True) == baseline, "STOP: non-Hollow file set, size or bytes changed")
    files = planner.source_files(saved["game_tree_sha"])
    recorded = read_json(staging / "source-manifest.json")
    need(set(recorded) == set(files), "Source manifest file set mismatch")
    actual, mutable = disk_manifest(game), {}
    for name, entry in files.items():
        need(recorded[name]["git_sha"] == entry["sha"], "Source manifest Git SHA mismatch")
        need(name in actual, "Target source missing after build: " + name)
        if name == "index.html":
            original = planner.blob(entry)
            need(recorded[name]["size"] == len(original) and recorded[name]["sha256"] == sha256(original), "Source index manifest was modified")
            need((game / name).read_bytes() == built_index(original, files, saved["target_sha"][:12]), "Built index cache keys/source mismatch")
        elif name in MUTABLE_TEST_OUTPUTS:
            original = planner.blob(entry)
            need(recorded[name]["size"] == len(original) and recorded[name]["sha256"] == sha256(original), "Mutable output source manifest was modified")
            mutable[name] = {"source": recorded[name], "result": actual[name]}
        else:
            data = (game / name).read_bytes()
            git_sha = hashlib.sha1(b"blob " + str(len(data)).encode() + b"\0" + data).hexdigest()
            need(git_sha == entry["sha"], "Target source changed during build/tests: " + name)
            need(recorded[name]["size"] == len(data) and recorded[name]["sha256"] == sha256(data), "Source manifest digest mismatch: " + name)
    for name in set(actual) - set(files):
        need(name == "build-info.json" or name.startswith("vendor/"), "Unexpected generated game output: " + name)
    need(not (game / "node_modules").exists() and not any("node_modules" in PurePosixPath(name).parts for name in actual), "node_modules must be removed before upload")
    build = read_json(game / "build-info.json")
    package = read_json(game / "package.json")
    need(build.get("commit") == saved["target_sha"] and build.get("releaseId") == saved["target_sha"][:12] and build.get("version") == package.get("version"), "Build identity mismatch")
    for dependency in ("three", "peerjs"):
        need(build.get(dependency) == package.get("dependencies", {}).get(dependency), "Built dependency version mismatch")
    required = {"vendor/three/three.module.min.js", "vendor/three/three.core.min.js", "vendor/three/LICENSE", "vendor/peerjs.min.js", "vendor/peerjs-LICENSE"}
    need(isinstance(build.get("addons"), list), "Build addon manifest absent")
    required.update("vendor/three/addons/" + safe_path(name) for name in build["addons"])
    need(all(name in actual and actual[name]["size"] > 0 for name in required), "Built runtime/license output missing")
    result = {"verified": True, "scope": "Source/build identity and all non-Hollow bytes; runtime/visual gates remain separate workflow requirements", "target_sha": saved["target_sha"], "baseline_sha": saved["baseline_sha"], "baseline_run_id": saved["baseline_run_id"], "artifact_digest": saved["artifact"]["digest"], "preserved_files": len(baseline), "preserved_bytes": sum(v["size"] for v in baseline.values()), "mutable_test_outputs": mutable, "game_files": actual}
    write_json(staging / "manifest-verification.json", result)
    return {k: v for k, v in result.items() if k != "game_files"}


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    route = commands.add_parser("route")
    route.add_argument("--repository", required=True)
    route.add_argument("--target", required=True)
    route.add_argument("--run-id", type=int, required=True)
    route.add_argument("--output", required=True)
    route.add_argument("--github-output")
    for command in ("prepare", "verify-manifest"):
        child = commands.add_parser(command)
        child.add_argument("--route", required=True)
        child.add_argument("--staging", required=True)
    args = parser.parse_args(argv)
    try:
        if args.command == "route":
            result = Planner(GitHub(args.repository)).route(args.target, args.run_id)
            write_json(args.output, result)
            if args.github_output:
                with Path(args.github_output).open("a") as output:
                    output.write("mode=" + result["decision"] + "\n")
                    output.write("target=" + result["target_sha"] + "\n")
                    if result["decision"] == "quick":
                        output.write(f"baseline_run={result['baseline_run_id']}\nartifact_id={result['artifact']['id']}\n")
        else:
            saved = read_json(args.route)
            api = GitHub(saved.get("repository"))
            result = prepare(saved, args.staging, api) if args.command == "prepare" else verify_manifest(saved, args.staging, api)
        print(json.dumps(result, ensure_ascii=False))
        return 0
    except Exception as error:
        # Do not print subprocess stderr, environment variables or credentials.
        result = {"decision": "stop", "error": str(error) if isinstance(error, SafetyError) else type(error).__name__}
        if args.command == "route":
            write_json(args.output, result)
        print(json.dumps(result, ensure_ascii=False))
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
