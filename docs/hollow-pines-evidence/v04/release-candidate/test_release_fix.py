#!/usr/bin/env python3
"""Offline regression: real local Git/bare repositories, stub GitHub CLI.

Run: python qa/release-fix/test_release_fix.py
No GitHub, remote network, browser, deployment, or production source mutations.
PyYAML is used only to parse/compare the unchanged workflow structure.
"""
from __future__ import annotations
import json
import hashlib
import os
from pathlib import Path
import shutil
import subprocess
import tarfile
import tempfile
import unittest
from datetime import datetime, timezone
import yaml

HERE = Path(__file__).resolve().parent
REAL_GIT = shutil.which("git")
ENV = {**os.environ, "GIT_CONFIG_NOSYSTEM": "1", "GIT_CONFIG_GLOBAL": os.devnull, "GIT_ALLOW_PROTOCOL": "file", "GIT_TERMINAL_PROMPT": "0"}


def command(*args, cwd=None, check=True, env=None):
    return subprocess.run(args, cwd=cwd, env=env or ENV, text=True, capture_output=True, check=check)


def git(*args, cwd=None, check=True):
    return command(REAL_GIT, *args, cwd=cwd, check=check)


def tree_bytes(folder):
    return {p.relative_to(folder).as_posix(): p.read_bytes() for p in folder.rglob("*") if p.is_file()}


class ReleaseFix(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        if not REAL_GIT:
            raise unittest.SkipTest("git unavailable")
        cls.temp = tempfile.TemporaryDirectory(prefix=".offline-release-fix-", dir=HERE)
        cls.root = Path(cls.temp.name)
        cls.work = cls.root / "work"
        git("init", "-b", "main", str(cls.work))
        git("config", "user.name", "Offline release fixture", cwd=cls.work)
        git("config", "user.email", "fixture@example.invalid", cwd=cls.work)
        baseline_files = {
            "viewer/index.html": "studio root\n",
            "viewer/living-skin/index.html": "skin baseline\n",
            "viewer/hollow-pines/client.js": "export const revision = 'base';\n",
            "viewer/minecraft-buildings/index.html": '<link href="./workspace.css?v=base"><script src="./workspace.js?v=base"></script>\n',
            "viewer/minecraft-buildings/workspace.js": "const blueprint = 'unchanged';\n",
            "viewer/minecraft-buildings/prepared/models.json": '{"models":["fixture"]}\n',
            "viewer/construction-preview/index.html": '<script src="./workspace.js?v=base"></script>\n',
            "viewer/construction-preview/revision.json": '{"sha256":"fixture"}\n',
            "viewer/aero-world/vendor/three.module.js": "export const fixture = true;\n",
        }
        for name, value in baseline_files.items():
            path = cls.work / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(value)
        git("add", ".", cwd=cls.work)
        git("commit", "-m", "fixture baseline", cwd=cls.work)
        cls.first = git("rev-parse", "HEAD", cwd=cls.work).stdout.strip()
        for i in range(8):
            (cls.work / "history.txt").write_text(f"Historical revision {i}\n")
            git("add", "history.txt", cwd=cls.work)
            git("commit", "-m", f"fixture history {i}", cwd=cls.work)
        cls.base = git("rev-parse", "HEAD", cwd=cls.work).stdout.strip()
        cls.artifact = cls.root / "artifact.tar"
        with tarfile.open(cls.artifact, "w") as archive:
            archive.add(cls.work / "viewer", arcname=".")
        cls.targets = {}
        for branch, path, text in (
            ("hollow-change", "viewer/hollow-pines/client.js", "export const revision = 'candidate';\n"),
            ("skin-only", "viewer/living-skin/index.html", "skin current checkout\n"),
            ("blueprint-change", "viewer/minecraft-buildings/workspace.js", "const blueprint = 'current';\n"),
        ):
            git("checkout", "-b", branch, cls.base, cwd=cls.work)
            (cls.work / path).write_text(text)
            git("add", path, cwd=cls.work)
            git("commit", "-m", branch, cwd=cls.work)
            cls.targets[branch] = git("rev-parse", "HEAD", cwd=cls.work).stdout.strip()
        git("checkout", "-b", "bulk-mixed-change", cls.base, cwd=cls.work)
        bulk = cls.work / "projects/fixture-unrelated-project/generated"
        bulk.mkdir(parents=True)
        for i in range(6000):
            (bulk / f"non-whitelisted-fixture-path-{i:05d}.txt").write_text(f"Unrelated fixture {i}\n")
        git("add", "projects", cwd=cls.work)
        git("commit", "-m", "large unrelated fixture diff", cwd=cls.work)
        cls.targets["bulk-mixed-change"] = git("rev-parse", "HEAD", cwd=cls.work).stdout.strip()
        cls.bare = cls.root / "origin.git"
        git("clone", "--bare", str(cls.work), str(cls.bare))
        cls.bin = cls.root / "bin"
        cls.bin.mkdir()
        (cls.bin / "git").write_text("""#!/usr/bin/env python3
import json, os, sys
args=sys.argv[1:]
if args and args[0]=='fetch':
 with open(os.environ['FIXTURE_GIT_LOG'],'a') as out:out.write(json.dumps(args)+'\\n')
if args and args[0]=='diff' and os.environ.get('FIXTURE_DIFF_FAIL')=='1':
 # Exercise a real git-diff failure with a missing ref, not a fake exit status.
 os.execv(os.environ['FIXTURE_REAL_GIT'],[os.environ['FIXTURE_REAL_GIT'],'diff','--name-only','refs/fixture/missing-reference',args[-1]])
os.execv(os.environ['FIXTURE_REAL_GIT'],[os.environ['FIXTURE_REAL_GIT'],*args])
""")
        (cls.bin / "gh").write_text("""#!/usr/bin/env python3
import json, os, pathlib, shutil, sys
args=sys.argv[1:]
with open(os.environ['FIXTURE_GH_LOG'],'a') as out:out.write(json.dumps(args)+'\\n')
if args and args[0]=='api':
 if os.environ.get('FIXTURE_API_FAIL')=='1':sys.exit(72)
 print(pathlib.Path(os.environ['FIXTURE_RUNS']).read_text());sys.exit(0)
if args[:2]==['run','download']:
 dest=pathlib.Path(args[args.index('-D')+1]);dest.mkdir(parents=True,exist_ok=True)
 shutil.copyfile(os.environ['FIXTURE_ARTIFACT'],dest/'artifact.tar');sys.exit(0)
sys.exit(73)
""")
        for p in cls.bin.iterdir():
            p.chmod(0o755)

    @classmethod
    def tearDownClass(cls):
        cls.temp.cleanup()

    def checkout(self, branch="hollow-change", shallow=True):
        folder = self.root / (self.id().split(".")[-1] + "-checkout")
        args = ["clone", "--no-local", "--branch", branch]
        if shallow:
            args += ["--depth=1"]
        git(*args, self.bare.as_uri(), str(folder))
        self.assertEqual(git("rev-parse", "--is-shallow-repository", cwd=folder).stdout.strip(), "true" if shallow else "false")
        return folder

    def invoke(self, folder, refs=None, **extra):
        refs = refs if refs is not None else [self.base]
        state = folder / ".fixture"
        state.mkdir()
        runs = state / "runs.json"
        runs.write_text(json.dumps({"workflow_runs": [{"id": 900 + n, "head_sha": sha} for n, sha in enumerate(refs)]}))
        output, git_log, gh_log = (state / n for n in ("outputs", "git-log", "gh-log"))
        env = {**ENV, "PATH": str(self.bin) + os.pathsep + os.environ["PATH"],
               "GITHUB_REPOSITORY": "g2066203208-beep/mc-studio", "GITHUB_SHA": git("rev-parse", "HEAD", cwd=folder).stdout.strip(),
               "GITHUB_OUTPUT": str(output), "FIXTURE_REAL_GIT": REAL_GIT, "FIXTURE_RUNS": str(runs),
               "FIXTURE_GIT_LOG": str(git_log), "FIXTURE_GH_LOG": str(gh_log), "FIXTURE_ARTIFACT": str(self.artifact), **extra}
        head = env["GITHUB_SHA"]
        result = command("bash", str(HERE / "reuse-pages-site.sh"), cwd=folder, env=env)
        self.assertEqual(git("rev-parse", "HEAD", cwd=folder).stdout.strip(), head, "Optional fetch must never switch HEAD")
        fetches = [json.loads(line) for line in git_log.read_text().splitlines()] if git_log.exists() else []
        for args in fetches:
            self.assertEqual(args[:5], ["fetch", "--no-tags", "--depth=1", "origin", args[4]])
            self.assertEqual(len(args), 5)
            self.assertRegex(args[4], r"^[0-9a-fA-F]{40}$")
        self.assertLessEqual(len(fetches), 1)
        return output.read_text(), fetches, [json.loads(line) for line in gh_log.read_text().splitlines()], result

    def test_shallow_exact_fetch_and_snapshot_diff(self):
        folder = self.checkout()
        self.assertNotEqual(git("cat-file", "-e", self.base + "^{commit}", cwd=folder, check=False).returncode, 0)
        original = tree_bytes(folder / "viewer")
        output, fetches, calls, _ = self.invoke(folder)
        self.assertEqual(fetches, [["fetch", "--no-tags", "--depth=1", "origin", self.base]])
        self.assertEqual(git("diff", "--name-only", self.base, "HEAD", cwd=folder).stdout.strip(), "viewer/hollow-pines/client.js")
        self.assertEqual(git("rev-list", "--count", "HEAD", cwd=folder).stdout.strip(), "1", "Do not fetch target ancestry")
        self.assertEqual(output.strip(), "reused=false")
        self.assertEqual(tree_bytes(folder / "viewer"), original)
        self.assertFalse(any(c[:2] == ["run", "download"] for c in calls))

    def test_non_whitelist_blueprint_change_keeps_full_build_and_sources(self):
        folder = self.checkout("blueprint-change")
        original = tree_bytes(folder / "viewer")
        output, _, calls, _ = self.invoke(folder)
        self.assertEqual(output.strip(), "reused=false")
        self.assertEqual(tree_bytes(folder / "viewer"), original)
        self.assertFalse(any(c[:2] == ["run", "download"] for c in calls))

    def test_allowed_skin_snapshot_still_reuses_with_current_skin(self):
        folder = self.checkout("skin-only")
        output, fetches, calls, _ = self.invoke(folder)
        self.assertEqual(len(fetches), 1)
        self.assertIn("reused=true", output)
        self.assertEqual((folder / "viewer/living-skin/index.html").read_text(), "skin current checkout\n")
        self.assertEqual((folder / "viewer/hollow-pines/client.js").read_text(), "export const revision = 'base';\n")
        self.assertEqual(sum(c[:2] == ["run", "download"] for c in calls), 1)

    def test_unfetchable_valid_sha_falls_back_without_source_changes(self):
        folder = self.checkout()
        original = tree_bytes(folder / "viewer")
        output, fetches, _, result = self.invoke(folder, ["f" * 40])
        self.assertEqual(len(fetches), 1)
        self.assertIn("REUSE_BASELINE_FETCH_UNAVAILABLE", result.stdout)
        self.assertEqual(output.strip(), "reused=false")
        self.assertEqual(tree_bytes(folder / "viewer"), original)

    def test_full_checkout_never_adds_fetch(self):
        folder = self.checkout(shallow=False)
        output, fetches, _, _ = self.invoke(folder)
        self.assertEqual(fetches, [])
        self.assertEqual(output.strip(), "reused=false")

    def test_many_candidate_runs_have_at_most_one_exact_fetch(self):
        folder = self.checkout()
        output, fetches, _, _ = self.invoke(folder, ["e" * 40, self.base, self.first] * 3)
        self.assertEqual(len(fetches), 1)
        self.assertEqual(fetches[0][-1], "e" * 40)
        self.assertEqual(output.strip(), "reused=false")

    def test_invalid_sha_is_skipped_before_fetch(self):
        folder = self.checkout()
        output, fetches, _, _ = self.invoke(folder, ["--unshallow", "badsha", self.base])
        self.assertEqual(fetches, [["fetch", "--no-tags", "--depth=1", "origin", self.base]])
        self.assertEqual(output.strip(), "reused=false")

    def test_failed_diff_never_downloads_a_reuse_artifact(self):
        folder = self.checkout("skin-only", shallow=False)
        original = tree_bytes(folder / "viewer")
        output, fetches, calls, result = self.invoke(folder, FIXTURE_DIFF_FAIL="1")
        self.assertEqual(output.strip(), "reused=false")
        self.assertEqual(fetches, [])
        self.assertFalse(any(c[:2] == ["run", "download"] for c in calls))
        self.assertEqual(tree_bytes(folder / "viewer"), original)
        self.assertIn("REUSE_SNAPSHOT_DIFF_UNAVAILABLE", result.stdout)
        self.assertIn("missing-reference", result.stderr)

    def test_large_non_whitelist_diff_cannot_be_reused(self):
        folder = self.checkout("bulk-mixed-change")
        original = tree_bytes(folder / "viewer")
        output, fetches, calls, _ = self.invoke(folder)
        paths = git("diff", "--name-only", self.base, "HEAD", cwd=folder).stdout
        self.assertEqual(len(paths.splitlines()), 6000)
        self.assertGreater(len(paths.encode()), 128 * 1024)
        self.assertEqual(output.strip(), "reused=false")
        self.assertEqual(len(fetches), 1)
        self.assertFalse(any(c[:2] == ["run", "download"] for c in calls))
        self.assertEqual(tree_bytes(folder / "viewer"), original)

    def test_api_failure_keeps_full_build_without_fetch(self):
        folder = self.checkout()
        output, fetches, _, _ = self.invoke(folder, FIXTURE_API_FAIL="1")
        self.assertEqual(output.strip(), "reused=false")
        self.assertEqual(fetches, [])

    def test_yaml_has_only_conditional_checkout_change(self):
        before = yaml.safe_load((HERE / "baseline-deploy-viewer.yml").read_text())
        after = yaml.safe_load((HERE / "deploy-viewer.yml").read_text())
        old = next(s for s in before["jobs"]["build"]["steps"] if s.get("name") == "Checkout viewer")
        new = next(s for s in after["jobs"]["build"]["steps"] if s.get("name") == "Checkout viewer")
        expected = "${{ github.event_name == 'push' && startsWith(github.event.head_commit.message, 'hollow-pines:') && '1' || '0' }}"
        self.assertEqual(new["with"]["fetch-depth"], expected)
        new["with"]["fetch-depth"] = old["with"]["fetch-depth"]
        self.assertEqual(after, before, "No validation, publishing, concurrency, or unrelated workflow changes")
        command("bash", "-n", str(HERE / "reuse-pages-site.sh"))


if __name__ == "__main__":
    suite = unittest.defaultTestLoader.loadTestsFromTestCase(ReleaseFix)
    names = [case.id() for case in suite]
    result = unittest.TextTestRunner(verbosity=2).run(suite)
    report = {
        "scope": "Offline local Git/bare-repository semantics and workflow structure; no GitHub/browser/deployment or acceleration benchmark",
        "baseline_commit": "95d5c2eb40a17af156567bf7059fcfaae48efa58",
        "tested_at_utc": datetime.now(timezone.utc).isoformat(),
        "candidate_sha256": {name: hashlib.sha256((HERE / name).read_bytes()).hexdigest() for name in ("deploy-viewer.yml", "reuse-pages-site.sh", "test_release_fix.py")},
        "tests": names, "run": result.testsRun,
        "failures": [(case.id(), details) for case, details in result.failures],
        "errors": [(case.id(), details) for case, details in result.errors],
        "skipped": [(case.id(), reason) for case, reason in result.skipped],
        "passed": result.wasSuccessful() and not result.skipped,
    }
    (HERE / "test-results.json").write_text(json.dumps(report, indent=2) + "\n")
    raise SystemExit(0 if report["passed"] else 1)
