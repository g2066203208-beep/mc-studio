"""Verify a horn session's gameplay log and actual untrimmed capture in one pass."""
import argparse
import hashlib
import json
from pathlib import Path
import subprocess

from verify_horn_live import check, load_runs
from verify_horn_audio import run

KINDS = ("baseline", "wrong-valve", "held-breath")


def digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def verify(log, audio, cues, revision):
    inputs = (log, audio, cues)
    if not all(p.is_file() and p.stat().st_size > 0 for p in inputs):
        raise ValueError("need nonempty original log, capture, and grading windows")
    before = [digest(path) for path in inputs]
    sessions = load_runs(log.read_text(encoding="utf-8", errors="replace"))
    if len(sessions) != len(KINDS):
        raise ValueError(f"need exactly {len(KINDS)} practice sessions, got {len(sessions)}")
    gameplay = [check(session, kind) for kind, session in zip(KINDS, sessions)]
    run(audio, cues)
    after = [digest(path) for path in inputs]
    if after != before:
        raise ValueError("inputs changed during verification")
    return {
        "source_revision": revision,
        "gameplay": gameplay,
        "captured_audio": "ten baseline pitches and two rests passed",
        "sha256": dict(zip(("raw_log", "raw_capture", "grading_windows"), after)),
        "scope": "evidence checks only; inspect actual user input, lossless audio provenance, and video separately",
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("log", type=Path)
    parser.add_argument("capture", type=Path)
    parser.add_argument("windows", type=Path)
    parser.add_argument("revision", help="Git commit used to run the source client")
    args = parser.parse_args()
    try:
        report = verify(args.log, args.capture, args.windows, args.revision)
    except (OSError, ValueError, KeyError, subprocess.CalledProcessError) as error:
        parser.error(str(error))
    print(json.dumps(report, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
