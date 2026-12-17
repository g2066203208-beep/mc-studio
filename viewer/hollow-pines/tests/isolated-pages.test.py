#!/usr/bin/env python3
"""Offline release safety checks. No network, credentials, deploy, or game mocks.

Synthetic tiny Git objects/archives exercise release semantics only. Actual game
simulation, WebGL, touch, WebRTC and visual checks remain separate required gates.
Run: python3 -B viewer/hollow-pines/tests/isolated-pages.test.py
"""
import base64
from copy import deepcopy
import hashlib
import importlib.util
import io
import json
import os
from pathlib import Path
import shutil
import stat
import tarfile
import tempfile
import unittest
from unittest.mock import patch
import warnings
import zipfile

SPEC = importlib.util.spec_from_file_location("isolated_pages", Path(__file__).resolve().parents[1] / "scripts/isolated-pages.py")
release = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(release)

BASE = "a" * 40
HEAD = "d" * 40
OTHER = "b" * 40
CURRENT_RUN = 300
BASE_RUN = 200
WORKFLOW_ID = 88


def git_hash(kind, data):
    return hashlib.sha1(kind.encode() + b" " + str(len(data)).encode() + b"\0" + data).hexdigest()


def source_fixture():
    source = {name: ("// exact fixture: " + name + "\n").encode() for name in
              ("client.js", "render.js", "pixel-pipeline.js", "world3d.js", "shared.js", "network.js", "audio.js")}
    source.update({
        "index.html": b'<html><link href="./style.css"><script type="importmap">{"imports":{"three":"./vendor/three/three.module.min.js"}}</script><script type="module" src="./client.js"></script></html>',
        "style.css": b"canvas { image-rendering: pixelated; }\n",
        "package.json": json.dumps({"version": "0.4.0", "dependencies": {"three": "0.180.0", "peerjs": "1.5.5"}}).encode(),
        "package-lock.json": b'{"lockfileVersion":3}\n',
        "scripts/build.mjs": b"// synthetic build identity fixture, never executed\n",
        "tests/client-demo-result.json": b'{"fixture":"source"}\n',
        "assets/pbr/sources.json": b'{"original":true}\n',
    })
    return source


def make_archive(path, entries=None, zip_entries=None):
    entries = entries if entries is not None else [
        {"name": ".", "type": tarfile.DIRTYPE},
        {"name": "./index.html", "data": b"baseline root bytes\n"},
        {"name": "./werewolf/index.html", "data": b"unchanged other game bytes\n"},
        {"name": "./assets/other.bin", "data": bytes(range(32))},
        {"name": "./hollow-pines/index.html", "data": b"old game\n"},
    ]
    buffer = io.BytesIO()
    with tarfile.open(fileobj=buffer, mode="w") as tar:
        for entry in entries:
            data = entry.get("data", b"")
            info = tarfile.TarInfo(entry["name"])
            info.type = entry.get("type", tarfile.REGTYPE)
            info.size = len(data) if info.isfile() else 0
            info.linkname = entry.get("linkname", "")
            info.mode = 0o755 if info.isdir() else 0o644
            tar.addfile(info, io.BytesIO(data) if info.isfile() else None)
    with warnings.catch_warnings():
        warnings.simplefilter("ignore", UserWarning)
        with zipfile.ZipFile(path, "w", compression=zipfile.ZIP_DEFLATED) as archive:
            for entry in zip_entries or [{"name": "artifact.tar", "data": buffer.getvalue()}]:
                info = zipfile.ZipInfo(entry["name"])
                info.external_attr = entry.get("mode", stat.S_IFREG | 0o644) << 16
                archive.writestr(info, entry.get("data", buffer.getvalue()))
    return {"id": 91, "name": "github-pages", "size_in_bytes": path.stat().st_size,
            "digest": "sha256:" + release.file_hash(path), "expired": False,
            "workflow_run": {"id": BASE_RUN, "head_sha": BASE, "head_branch": "main", "repository_id": 5, "head_repository_id": 5}}


def run_metadata(run_id, head, created, updated, conclusion="success", attempt=1):
    return {"id": run_id, "workflow_id": WORKFLOW_ID, "head_sha": head,
            "head_branch": "main", "repository": {"full_name": release.REPOSITORY},
            "head_repository": {"full_name": release.REPOSITORY}, "event": "push",
            "status": "completed", "conclusion": conclusion, "run_attempt": attempt,
            "created_at": created, "updated_at": updated}


def deploy_job(completed="2026-12-17T01:09:00Z", conclusion="success"):
    return {"name": "deploy", "status": "completed", "conclusion": conclusion,
            "steps": [{"name": "Deploy website", "status": "completed", "conclusion": "success", "completed_at": completed}]}


class FakeAPI:
    """Strict in-memory official API response fixture; unknown endpoints fail."""
    def __init__(self, archive):
        self.values, self.calls, self.jobs, self.artifacts = {}, [], {}, {}
        self.archive = archive
        self.source = source_fixture()
        self.base_paths = {"viewer/hollow-pines/" + p: data for p, data in self.source.items()}
        self.base_paths["viewer/hollow-pines/render.js"] = b"// older renderer\n"
        self.base_paths.update({"viewer/index.html": b"root source\n", "viewer/werewolf/index.html": b"other source\n",
                               release.WORKFLOW: b"old workflow\n", ".github/workflows/hollow-pines-preflight.yml": b"old preflight\n"})
        self.target_paths = {**self.base_paths, **{"viewer/hollow-pines/" + p: data for p, data in self.source.items()}}
        self.set_trees()
        self.current = run_metadata(CURRENT_RUN, HEAD, "2026-12-17T03:00:00Z", "2026-12-17T03:01:00Z", None)
        self.current["status"] = "in_progress"
        self.baseline = run_metadata(BASE_RUN, BASE, "2026-12-17T01:00:00Z", "2026-12-17T01:10:00Z")
        self.failed = run_metadata(250, OTHER, "2026-12-17T02:00:00Z", "2026-12-17T02:10:00Z", "failure")
        self.runs = [self.current, self.failed, self.baseline]
        self.jobs[BASE_RUN] = [deploy_job()]
        self.jobs[250] = [{"name": "deploy", "conclusion": "skipped", "steps": []}]
        self.values["actions/workflows/deploy-viewer.yml"] = {"id": WORKFLOW_ID, "path": release.WORKFLOW, "state": "active"}
        self.values["git/ref/heads/main"] = {"object": {"sha": HEAD}}
        self.values[f"compare/{BASE}...{HEAD}?per_page=1"] = {"status": "ahead", "merge_base_commit": {"sha": BASE}, "files": []}
        self.artifacts[BASE_RUN] = [make_archive(archive)]

    def set_trees(self):
        for commit, paths in ((BASE, self.base_paths), (HEAD, self.target_paths)):
            tree = self.make_tree(paths)
            self.values["git/commits/" + commit] = {"sha": commit, "tree": {"sha": tree}}

    def make_tree(self, paths):
        nested = {}
        for path, data in paths.items():
            parts = path.split("/")
            parent = nested
            for name in parts[:-1]:
                parent = parent.setdefault(name, {})
            parent[parts[-1]] = data

        def emit(tree):
            entries, raw = [], bytearray()
            for name, value in sorted(tree.items()):
                if isinstance(value, dict):
                    sha, mode, kind = emit(value), "040000", "tree"
                else:
                    data, mode = value if isinstance(value, tuple) else (value, "100644")
                    sha, kind = git_hash("blob", data), "blob"
                    self.values["git/blobs/" + sha] = {"sha": sha, "encoding": "base64", "size": len(data), "content": base64.b64encode(data).decode()}
                entries.append({"path": name, "mode": mode, "type": kind, "sha": sha})
                raw.extend((mode.lstrip("0") + " " + name).encode() + b"\0" + bytes.fromhex(sha))
            sha = git_hash("tree", bytes(raw))
            self.values["git/trees/" + sha] = {"sha": sha, "truncated": False, "tree": entries}
            return sha
        return emit(nested)

    def get(self, endpoint):
        self.calls.append(endpoint)
        if endpoint == f"actions/runs/{CURRENT_RUN}":
            return deepcopy(self.current)
        if endpoint not in self.values:
            raise AssertionError("Unexpected API get: " + endpoint)
        return deepcopy(self.values[endpoint])

    def pages(self, endpoint, key):
        self.calls.append(endpoint)
        if endpoint == f"actions/workflows/{WORKFLOW_ID}/runs?branch=main" and key == "workflow_runs":
            return iter(deepcopy(self.runs))
        if endpoint.endswith("/jobs?filter=latest") and key == "jobs":
            run_id = int(endpoint.split("/")[2])
            return iter(deepcopy(self.jobs[run_id]))
        if endpoint.endswith("/artifacts") and key == "artifacts":
            run_id = int(endpoint.split("/")[2])
            return iter(deepcopy(self.artifacts[run_id]))
        raise AssertionError("Unexpected API pages: " + endpoint)

    def download(self, artifact_id, target):
        if artifact_id not in {a["id"] for entries in self.artifacts.values() for a in entries}:
            raise AssertionError("Unexpected artifact download")
        with target.open("xb") as output:
            output.write(self.archive.read_bytes())


class ReleaseCase(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory(prefix="hollow-release-test-")
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.api = FakeAPI(self.root / "baseline.zip")
        # Do not read a CI token or bind synthetic fixtures to actual CI IDs.
        self.environment = patch.dict(os.environ, {"GITHUB_SHA": "", "GITHUB_RUN_ID": ""})
        self.environment.start()
        self.addCleanup(self.environment.stop)

    def route(self, pin=None, preflight_pin=None):
        return release.Planner(self.api, bootstrap_pin=pin, preflight_pin=preflight_pin).route(HEAD, CURRENT_RUN)

    def prepared(self):
        route, staging = self.route(), self.root / "new-stage"
        release.prepare(route, staging, self.api)
        return route, staging

    def synthetic_build_outputs(self, route, staging):
        game = staging / "site/hollow-pines"
        source = self.api.source
        (game / "index.html").write_bytes(release.built_index(source["index.html"], source, HEAD[:12]))
        outputs = ("vendor/three/three.module.min.js", "vendor/three/three.core.min.js", "vendor/three/LICENSE", "vendor/peerjs.min.js", "vendor/peerjs-LICENSE", "vendor/three/addons/postprocessing/Pass.js")
        for name in outputs:
            path = game / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(b"synthetic fixture only; not runtime validation\n")
        release.write_json(game / "build-info.json", {"version": "0.4.0", "commit": HEAD, "releaseId": HEAD[:12], "three": "0.180.0", "peerjs": "1.5.5", "addons": ["postprocessing/Pass.js"]})
        (game / "tests/client-demo-result.json").write_text('{"fixture":"test result"}\n')


class RouteTests(ReleaseCase):
    def test_only_game_changes_route_quick(self):
        route = self.route()
        self.assertEqual(route["decision"], "quick")
        self.assertEqual(route["baseline_run_id"], BASE_RUN)
        self.assertEqual(route["baseline_deployed_at"], "2026-12-17T01:09:00Z")
        self.assertEqual(route["changed_allowed_paths"], [release.GAME])

    def test_mixed_site_assets_scripts_and_other_workflow_route_full(self):
        for name in ("viewer/werewolf/index.html", "assets/changed.bin", "scripts/changed.sh", "projects/new.txt", ".github/workflows/another.yml"):
            with self.subTest(path=name):
                self.api.target_paths[name] = b"mixed change"
                self.api.set_trees()
                self.assertEqual(self.route()["decision"], "full")
                self.api.target_paths = {**self.api.base_paths, **{"viewer/hollow-pines/" + p: v for p, v in self.api.source.items()}}

    def test_large_change_set_uses_trees_not_capped_compare_files(self):
        self.api.target_paths.update({f"assets/object-{i}.bin": str(i).encode() for i in range(501)})
        self.api.set_trees()
        self.assertEqual(self.route()["decision"], "full")
        self.assertEqual(self.api.values[f"compare/{BASE}...{HEAD}?per_page=1"]["files"], [])

    def test_narrow_hollow_docs_allowed(self):
        for name in (*release.DOC_FILES, "docs/hollow-pines-evidence/run/report.json"):
            self.api.target_paths[name] = b"project evidence"
        self.api.set_trees()
        self.assertEqual(self.route()["decision"], "quick")

    def test_preflight_requires_its_separate_exact_blob_pin(self):
        content = b"reviewed own preflight\n"
        self.api.target_paths[release.PREFLIGHT] = content
        self.api.set_trees()
        self.assertEqual(self.route(preflight_pin="")["decision"], "full")
        self.assertEqual(self.route(preflight_pin="e" * 40)["decision"], "full")
        self.assertEqual(self.route(preflight_pin=git_hash("blob", content))["decision"], "quick")

    def test_bootstrap_workflow_requires_exact_blob_pin(self):
        content = b"reviewed new workflow\n"
        self.api.target_paths[release.WORKFLOW] = content
        self.api.set_trees()
        self.assertEqual(self.route(pin="")["decision"], "full")
        self.assertEqual(self.route(pin="e" * 40)["decision"], "full")
        self.assertEqual(self.route(pin=git_hash("blob", content))["decision"], "quick")

    def test_docs_only_skip_without_artifact_lookup(self):
        self.api.target_paths = {**self.api.base_paths, "docs/HANDOFF.md": b"updated"}
        self.api.set_trees()
        self.assertEqual(self.route()["decision"], "skip")
        self.assertFalse(any(endpoint.endswith("/artifacts") for endpoint in self.api.calls))

    def test_already_deployed_target_skips(self):
        self.api.baseline["head_sha"] = HEAD
        self.assertEqual(self.route()["decision"], "skip")

    def test_old_diverged_or_stale_target_stops(self):
        endpoint = f"compare/{BASE}...{HEAD}?per_page=1"
        for status in ("behind", "diverged", "identical"):
            with self.subTest(status=status):
                self.api.values[endpoint]["status"] = status
                with self.assertRaisesRegex(release.SafetyError, "old or diverged"):
                    self.route()
        self.api.values["git/ref/heads/main"]["object"]["sha"] = OTHER
        with self.assertRaisesRegex(release.SafetyError, "no longer current main"):
            self.route()

    def test_newer_deploy_followed_by_workflow_failure_stops(self):
        self.api.jobs[250] = [deploy_job("2026-12-17T02:09:00Z", "failure")]
        with self.assertRaisesRegex(release.SafetyError, "workflow failed afterwards"):
            self.route()

    def test_old_run_rerun_later_is_selected_by_deployment_time(self):
        rerun = run_metadata(100, BASE, "2026-12-16T01:00:00Z", "2026-12-17T02:40:00Z", attempt=2)
        self.api.runs.append(rerun)
        self.api.jobs[100] = [deploy_job("2026-12-17T02:39:00Z")]
        self.api.artifacts[100] = [dict(self.api.artifacts[BASE_RUN][0], workflow_run={**self.api.artifacts[BASE_RUN][0]["workflow_run"], "id": 100})]
        route = self.route()
        self.assertEqual(route["baseline_run_id"], 100)
        self.assertEqual(route["baseline_attempt"], 2)

    def test_old_run_rerun_postdeploy_failure_is_not_missed(self):
        rerun = run_metadata(100, BASE, "2026-12-16T01:00:00Z", "2026-12-17T02:40:00Z", "failure", 2)
        self.api.runs.append(rerun)
        self.api.jobs[100] = [deploy_job("2026-12-17T02:39:00Z", "failure")]
        with self.assertRaisesRegex(release.SafetyError, "workflow failed afterwards"):
            self.route()

    def test_rerun_with_unknown_previous_attempt_state_stops(self):
        self.api.failed["run_attempt"] = 2
        with self.assertRaisesRegex(release.SafetyError, "previous attempt"):
            self.route()

    def test_confirmed_older_rerun_cannot_block_newer_success(self):
        old = run_metadata(20, BASE, "2026-12-15T01:00:00Z", "2026-12-16T01:00:00Z", "failure", 2)
        self.api.runs.append(old)
        self.api.jobs[20] = [{"name": "deploy", "conclusion": "skipped", "steps": []}]
        self.assertEqual(self.route()["decision"], "quick")
        self.assertNotIn("actions/runs/20/jobs?filter=latest", self.api.calls)

    def test_updated_at_is_only_upper_bound_not_deployment_order(self):
        self.api.baseline["updated_at"] = "2026-12-17T02:59:00Z"
        self.api.failed["conclusion"] = "success"
        self.api.jobs[250] = [deploy_job("2026-12-17T02:09:00Z")]
        self.api.failed["head_sha"] = BASE
        self.api.artifacts[250] = [dict(self.api.artifacts[BASE_RUN][0], workflow_run={**self.api.artifacts[BASE_RUN][0]["workflow_run"], "id": 250})]
        self.assertEqual(self.route()["baseline_run_id"], 250)

    def test_other_active_run_even_older_than_baseline_stops(self):
        old = run_metadata(10, BASE, "2026-12-15T01:00:00Z", "2026-12-15T01:01:00Z")
        self.api.runs.append(old)
        for status in ("queued", "in_progress", "waiting", "pending", "requested"):
            with self.subTest(status=status):
                old["status"] = status
                with self.assertRaisesRegex(release.SafetyError, "queued or active"):
                    self.route()

    def test_missing_duplicate_wrong_repository_and_truncated_metadata_stop(self):
        self.api.runs.append(deepcopy(self.api.baseline))
        with self.assertRaisesRegex(release.SafetyError, "Duplicate"):
            self.route()
        self.api.runs.pop()
        self.api.current["repository"]["full_name"] = "elsewhere/repo"
        with self.assertRaisesRegex(release.SafetyError, "repository"):
            self.route()
        self.api.current["repository"]["full_name"] = release.REPOSITORY
        tree = self.api.values["git/commits/" + HEAD]["tree"]["sha"]
        self.api.values["git/trees/" + tree]["truncated"] = True
        with self.assertRaisesRegex(release.SafetyError, "truncated"):
            self.route()

    def test_missing_deploy_step_in_success_run_stops(self):
        self.api.jobs[BASE_RUN] = [{"name": "deploy", "conclusion": "success", "steps": []}]
        with self.assertRaisesRegex(release.SafetyError, "no known deploy step"):
            self.route()

    def test_missing_or_expired_artifact_routes_full_but_bad_metadata_stops(self):
        original = deepcopy(self.api.artifacts[BASE_RUN])
        self.api.artifacts[BASE_RUN] = []
        self.assertEqual(self.route()["decision"], "full")
        self.api.artifacts[BASE_RUN] = deepcopy(original)
        self.api.artifacts[BASE_RUN][0]["expired"] = True
        self.assertEqual(self.route()["decision"], "full")
        self.api.artifacts[BASE_RUN] = deepcopy(original)
        self.api.artifacts[BASE_RUN][0]["workflow_run"]["id"] = 999
        with self.assertRaisesRegex(release.SafetyError, "different run"):
            self.route()
        self.api.artifacts[BASE_RUN] = deepcopy(original)
        self.api.artifacts[BASE_RUN][0]["digest"] = ""
        with self.assertRaisesRegex(release.SafetyError, "digest/size"):
            self.route()


class ArchiveTests(ReleaseCase):
    def scan(self, entries=None, zip_entries=None):
        path = self.root / "check.zip"
        artifact = make_archive(path, entries, zip_entries)
        return release.pages_manifest(path, artifact)

    def test_valid_archive_preserves_exact_other_files(self):
        result = release.pages_manifest(self.api.archive, self.api.artifacts[BASE_RUN][0])
        self.assertEqual(set(result), {"index.html", "werewolf/index.html", "assets/other.bin"})
        self.assertEqual(result["index.html"]["sha256"], release.sha256(b"baseline root bytes\n"))

    def test_traversal_absolute_backslash_control_paths_rejected(self):
        for name in ("../escape", "/absolute", "safe/../../escape", "a\\b", "bad\nname"):
            with self.subTest(name=repr(name)), self.assertRaises(release.SafetyError):
                self.scan([{"name": "index.html", "data": b"root"}, {"name": name, "data": b"bad"}])

    def test_links_devices_fifo_rejected(self):
        for kind in (tarfile.SYMTYPE, tarfile.LNKTYPE, tarfile.CHRTYPE, tarfile.BLKTYPE, tarfile.FIFOTYPE):
            with self.subTest(kind=kind), self.assertRaisesRegex(release.SafetyError, "links/devices"):
                self.scan([{"name": "index.html", "data": b"root"}, {"name": "bad", "type": kind, "linkname": "index.html"}])

    def test_normalized_duplicate_and_ancestor_conflicts_rejected(self):
        cases = [
            [{"name": "index.html", "data": b"a"}, {"name": "./index.html", "data": b"b"}],
            [{"name": "a", "data": b"file"}, {"name": "a/b", "data": b"child"}],
            [{"name": "a/b", "data": b"child"}, {"name": "a", "data": b"file"}],
        ]
        for entries in cases:
            with self.subTest(entries=entries), self.assertRaises(release.SafetyError):
                self.scan(entries)

    def test_zip_duplicate_link_or_unexpected_payload_rejected(self):
        cases = [
            [{"name": "artifact.tar"}, {"name": "./artifact.tar"}],
            [{"name": "artifact.tar", "mode": stat.S_IFLNK | 0o777}],
            [{"name": "different.tar"}],
        ]
        for entries in cases:
            with self.subTest(entries=entries), self.assertRaises(release.SafetyError):
                self.scan(zip_entries=entries)

    def test_actual_zip_digest_must_match(self):
        metadata = deepcopy(self.api.artifacts[BASE_RUN][0])
        metadata["digest"] = "sha256:" + "0" * 64
        with self.assertRaisesRegex(release.SafetyError, "digest/size mismatch"):
            release.pages_manifest(self.api.archive, metadata)


class AssemblyTests(ReleaseCase):
    @unittest.skipUnless(os.environ.get("HOLLOW_BASELINE_ARCHIVE"), "Optional authorized real Pages archive not supplied")
    def test_real_baseline_archive_restoration_and_tamper_rejection(self):
        """Actual 51 MB baseline archive; Git transport/build outputs stay offline fixtures."""
        self.api.archive = Path(os.environ["HOLLOW_BASELINE_ARCHIVE"]).resolve()
        artifact = {"id": 17062861440, "name": "github-pages", "size_in_bytes": 51416448,
                    "digest": "sha256:4ed0760a61d134a06c7aa0521bc1dae4876977501749aa8e95512a862387311b",
                    "expired": False, "workflow_run": {"id": BASE_RUN, "head_sha": BASE, "head_branch": "main", "repository_id": 5, "head_repository_id": 5}}
        self.api.artifacts[BASE_RUN] = [artifact]
        game_source = Path(__file__).resolve().parents[1]
        self.api.source = {path.relative_to(game_source).as_posix(): path.read_bytes()
                           for path in game_source.rglob("*")
                           if path.is_file() and not any(part in ("node_modules", "__pycache__", "vendor") for part in path.relative_to(game_source).parts)}
        self.api.target_paths.update({"viewer/hollow-pines/" + path: data for path, data in self.api.source.items()})
        self.api.set_trees()
        route, staging = self.prepared()
        self.synthetic_build_outputs(route, staging)
        result = release.verify_manifest(route, staging, self.api)
        self.assertTrue(result["verified"])
        self.assertEqual(result["preserved_files"], 16215)
        self.assertEqual(result["preserved_bytes"], 64566584)
        other = staging / "site/index.html"
        original = other.read_bytes()
        other.write_bytes(original + b"tampered")
        with self.assertRaisesRegex(release.SafetyError, "non-Hollow"):
            release.verify_manifest(route, staging, self.api)
        other.write_bytes(original)
        (staging / "site/hollow-pines/render.js").write_text("// source tampered\n")
        with self.assertRaisesRegex(release.SafetyError, "Target source changed"):
            release.verify_manifest(route, staging, self.api)
        print(json.dumps({"real_baseline_zip_digest": artifact["digest"], "preserved_files": result["preserved_files"],
                          "preserved_bytes": result["preserved_bytes"], "actual_local_game_source_files": len(self.api.source),
                          "non_hollow_tamper_rejected": True, "source_tamper_rejected": True,
                          "scope": "Offline assembly against actual baseline ZIP; Git API and generated vendor outputs are fixtures, not runtime or publication evidence"}))

    def test_prepare_and_verify_preserve_bytes_and_exact_source(self):
        route, staging = self.prepared()
        game = staging / "site/hollow-pines"
        for name, data in self.api.source.items():
            self.assertEqual((game / name).read_bytes(), data)
        self.synthetic_build_outputs(route, staging)
        result = release.verify_manifest(route, staging, self.api)
        self.assertTrue(result["verified"])
        self.assertEqual(result["preserved_files"], 3)
        self.assertIn("tests/client-demo-result.json", result["mutable_test_outputs"])

    def test_staging_must_be_new_and_absolute(self):
        route = self.route()
        for path in (self.root, Path("relative-stage")):
            with self.subTest(path=path), self.assertRaisesRegex(release.SafetyError, "NEW absolute"):
                release.prepare(route, path, self.api)

    def test_api_blob_bytes_must_match_git_sha(self):
        planner = release.Planner(self.api)
        files = planner.source_files(self.route()["game_tree_sha"])
        entry = files["render.js"]
        self.api.values["git/blobs/" + entry["sha"]]["content"] = base64.b64encode(b"corrupted").decode()
        self.api.values["git/blobs/" + entry["sha"]]["size"] = 9
        with self.assertRaisesRegex(release.SafetyError, "Git blob digest"):
            planner.blob(entry)

    def test_source_symlink_rejected(self):
        self.api.target_paths["viewer/hollow-pines/link"] = (b"../../other", "120000")
        self.api.set_trees()
        with self.assertRaisesRegex(release.SafetyError, "link/submodule"):
            release.prepare(self.route(), self.root / "new-stage", self.api)

    def test_modified_added_or_deleted_other_file_fails(self):
        route, staging = self.prepared()
        self.synthetic_build_outputs(route, staging)
        other = staging / "site/werewolf/index.html"
        original = other.read_bytes()
        other.write_bytes(b"changed by accidental build")
        with self.assertRaisesRegex(release.SafetyError, "non-Hollow"):
            release.verify_manifest(route, staging, self.api)
        other.unlink()
        with self.assertRaisesRegex(release.SafetyError, "non-Hollow"):
            release.verify_manifest(route, staging, self.api)
        other.write_bytes(original)
        (staging / "site/extra.txt").write_text("extra")
        with self.assertRaisesRegex(release.SafetyError, "non-Hollow"):
            release.verify_manifest(route, staging, self.api)

    def test_tampered_source_even_with_updated_local_manifest_fails(self):
        route, staging = self.prepared()
        self.synthetic_build_outputs(route, staging)
        file = staging / "site/hollow-pines/render.js"
        file.write_text("// changed while testing\n")
        manifest = release.read_json(staging / "source-manifest.json")
        manifest["render.js"].update(size=file.stat().st_size, sha256=release.file_hash(file))
        release.write_json(staging / "source-manifest.json", manifest)
        with self.assertRaisesRegex(release.SafetyError, "Target source changed"):
            release.verify_manifest(route, staging, self.api)

    def test_tampered_local_baseline_manifest_cannot_authorize_change(self):
        route, staging = self.prepared()
        self.synthetic_build_outputs(route, staging)
        (staging / "site/index.html").write_text("tampered")
        release.write_json(staging / "baseline-manifest.json", release.disk_manifest(staging / "site", True))
        with self.assertRaisesRegex(release.SafetyError, "baseline manifest was modified"):
            release.verify_manifest(route, staging, self.api)

    def test_saved_route_is_replayed_and_does_not_fall_back(self):
        route, staging = self.prepared()
        self.synthetic_build_outputs(route, staging)
        self.api.artifacts[BASE_RUN][0]["expired"] = True
        with self.assertRaisesRegex(release.SafetyError, "never switch to full"):
            release.verify_manifest(route, staging, self.api)

    def test_saved_route_tamper_and_ci_identity_mismatch_fail(self):
        route = self.route()
        route["artifact"]["id"] = 1234
        with self.assertRaisesRegex(release.SafetyError, "official metadata"):
            release.prepare(route, self.root / "new-stage", self.api)
        with patch.dict(os.environ, {"GITHUB_SHA": OTHER}), self.assertRaisesRegex(release.SafetyError, "GITHUB_SHA"):
            release.prepare(self.route(), self.root / "another-stage", self.api)

    def test_old_build_identity_index_and_missing_license_fail(self):
        route, staging = self.prepared()
        self.synthetic_build_outputs(route, staging)
        game = staging / "site/hollow-pines"
        info = release.read_json(game / "build-info.json")
        info["commit"] = BASE
        release.write_json(game / "build-info.json", info)
        with self.assertRaisesRegex(release.SafetyError, "Build identity"):
            release.verify_manifest(route, staging, self.api)
        self.synthetic_build_outputs(route, staging)
        (game / "index.html").write_bytes(self.api.source["index.html"])
        with self.assertRaisesRegex(release.SafetyError, "Built index"):
            release.verify_manifest(route, staging, self.api)
        self.synthetic_build_outputs(route, staging)
        (game / "vendor/three/LICENSE").unlink()
        with self.assertRaisesRegex(release.SafetyError, "runtime/license"):
            release.verify_manifest(route, staging, self.api)

    def test_unexpected_outputs_node_modules_and_symlinks_fail(self):
        route, staging = self.prepared()
        self.synthetic_build_outputs(route, staging)
        game = staging / "site/hollow-pines"
        extra = game / "node_modules/dependency/index.js"
        extra.parent.mkdir(parents=True)
        extra.write_text("dependency")
        with self.assertRaises(release.SafetyError):
            release.verify_manifest(route, staging, self.api)
        shutil.rmtree(game / "node_modules")
        (game / "unexpected.txt").write_text("unexpected")
        with self.assertRaisesRegex(release.SafetyError, "Unexpected generated"):
            release.verify_manifest(route, staging, self.api)
        (game / "unexpected.txt").unlink()
        (game / "vendor/unsafe-link").symlink_to("/tmp")
        with self.assertRaisesRegex(release.SafetyError, "symlink/special"):
            release.verify_manifest(route, staging, self.api)


if __name__ == "__main__":
    unittest.main(verbosity=2)
