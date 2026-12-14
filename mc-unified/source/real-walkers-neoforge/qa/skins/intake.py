#!/usr/bin/env python3
"""Validate an explicit Living Skin allowlist and stage Godone assets offline."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import tempfile

from PIL import Image

DIGEST = re.compile(r"[0-9a-f]{64}\Z")
SAFE = re.compile(r"[A-Za-z0-9_-]+\Z")
PUPILLESS_2861 = [(9, 12, 2, 1), (13, 12, 2, 1)]
MAX_FRAMES = 12


def require(condition, message):
    if not condition:
        raise ValueError(message)


def rgba(path, size):
    with Image.open(path) as img:
        require(img.format == "PNG" and img.size == size and
                getattr(img, "n_frames", 1) == 1, f"{path.name}: expected single PNG {size}")
        return img.convert("RGBA")


def sha(data):
    return hashlib.sha256(data).hexdigest()


def check_digest(expected, actual):
    require(isinstance(expected, str) and DIGEST.fullmatch(expected) and
            expected == actual, "Pixel digest mismatch (or missing exact review pin)")


def inputs(row, root):
    skin_id = row["id"]
    require(isinstance(skin_id, str) and SAFE.fullmatch(skin_id), "Invalid ID")
    model = row["model"]
    require(model in ("wide", "slim"), "Invalid model")
    profile = row["review"]
    require(isinstance(profile, str) and profile.startswith("reviewed:") and
            len(profile) > len("reviewed:"), "Explicit review required")
    base = rgba(root / "skin" / f"{skin_id}.png", (64, 64))
    digest = row["digest"]
    check_digest(digest, sha(base.tobytes()))
    patches = []
    occupied = set()
    for j, patch in enumerate(row["patches"]):
        x, y, w, h = patch["rect"]
        require(all(type(v) is int for v in (x, y, w, h)) and
                0 <= x < x+w <= 64 and 0 <= y < y+h <= 64, "Invalid eye mask")
        region = {(u, v) for u in range(x, x+w) for v in range(y, y+h)}
        require(not region & occupied, "Overlapping eye masks")
        occupied |= region
        atlas = rgba(root / "patch" / skin_id / f"{j}.png", (w*4*15, h*4*16))
        # Pin decoded RGBA, independent of PNG metadata or encoder.
        check_digest(patch["digest"], sha(atlas.tobytes()))
        patches.append((x, y, w, h, atlas))
    require(1 <= len(patches) <= 8, "Missing or too many eye masks")
    if skin_id == "2861":
        require(model == "wide" and profile == "reviewed:pupilless:2861" and
                [p[:4] for p in patches] == PUPILLESS_2861 and row.get("pupilless") is True,
                "2861 requires exact, explicit no-pupil review")
    frames = row["frames"]
    require(2 <= len(frames) <= MAX_FRAMES, "Expected 2–12 reviewed frames")
    require(frames[0]["pose"] == "neutral", "First frame must be neutral")
    base256 = base.resize((256, 256), Image.Resampling.NEAREST)
    durations = []
    rendered = []
    for frame in frames:
        cell = frame["cell"]
        ticks = frame["ticks"]
        pose = frame["pose"]
        require(type(cell) is int and 0 <= cell < 240 and type(ticks) is int and
                0 < ticks <= 1200, "Invalid reviewed frame or tick duration")
        require(pose in ("neutral", "half", "closed", "left", "right", "up", "down"), "Unknown pose")
        if row.get("pupilless"):
            require(pose in ("neutral", "half", "closed"), "Pupilless skin cannot receive gaze")
        composition = base256.copy()
        for x, y, w, h, atlas in patches:
            x, y, w, h = x*4, y*4, w*4, h*4
            a, b = (cell % 15)*w, (cell // 15)*h
            selected = atlas.crop((a, b, a+w, b+h))
            original = base256.crop((x, y, x+w, y+h))
            require(selected.getchannel("A").tobytes() == original.getchannel("A").tobytes(),
                    "Approved frame alters original skin alpha")
            # Explicit review not automatic detection: preserve non-lid UV for a white-eye control.
            composition.paste(selected, (x, y))
        if pose == "neutral":
            require(composition.tobytes() == base256.tobytes(), "Neutral frame must be pixel-identical")
        check_digest(frame["digest"], sha(composition.tobytes()))
        rendered.append(composition)
        durations.append(ticks)
    require(any(x.tobytes() != base256.tobytes() for x in rendered), "Frames contain no visible change")
    return digest, model, base, rendered, durations


def stage(root, allowlist, destination):
    data = json.loads(allowlist.read_text(encoding="utf-8"))
    require(data["version"] == 1 and isinstance(data["skins"], list) and data["skins"],
            "Expected a nonempty version-1 explicit allowlist")
    require(not destination.exists(), "Destination already exists")
    require(destination.parent.is_dir(), "Destination parent must exist")
    with tempfile.TemporaryDirectory(prefix=".skin-intake-", dir=destination.parent) as scratch:
        result = Path(scratch) / "stage"
        catalog = result / "assets/realwalkers/npc_pool"
        textures = result / "assets/realwalkers/textures/entity/npc_pool"
        staging_table = result / "data/godone-qualified-npc-skins.staging.tsv"
        catalog.mkdir(parents=True)
        textures.mkdir(parents=True)
        staging_table.parent.mkdir(parents=True)
        seen = set()
        lines = []
        for row in data["skins"]:
            digest, model, base, rendered, durations = inputs(row, root)
            require(digest not in seen, "Original skin duplicated by RGBA digest")
            seen.add(digest)
            base.save(textures / f"{digest}.png")
            frame_dir = textures / digest
            frame_dir.mkdir()
            for i, img in enumerate(rendered):
                img.save(frame_dir / f"{i}.png")
            (catalog / f"{digest}.json").write_text(json.dumps({"frames": durations})+"\n")
            lines.append(f"{digest}\t{model}\tawaiting-live-npc-verification")
        staging_table.write_text("\n".join(lines)+"\n", encoding="utf-8")
        result.rename(destination)


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("source", type=Path, help="local unpacked LS-CORPUS-1 directory")
    cli.add_argument("allowlist", type=Path, help="local explicit allowlist JSON")
    cli.add_argument("destination", type=Path, help="new output directory (staging only)")
    args = cli.parse_args()
    stage(args.source, args.allowlist, args.destination)


if __name__ == "__main__":
    main()
