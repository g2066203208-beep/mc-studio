#!/usr/bin/env python3
"""Check native portal evidence. Game log corroborates, but does not replace, input/video capture."""
import argparse
import re
from pathlib import Path

DIMS = ("minecraft:overworld", "angel_cloud_gate:heaven", "minecraft:overworld")
EVENTS = [
    ("survival break", r"ANGEL_GATE opened via actual survival break.*entry={src}\s+exit={dst}(?:\s|$)"),
    ("destination block snapshot", r"NATIVE_CLOUD SNAPSHOT world={dst}(?:\s|$)"),
    ("destination chunks staged", r"NATIVE_SCENE client prepared [1-9]\d* chunks for {dst}(?:\s|$)"),
    ("actual native transfer", r"NATIVE_CLOUD native transport reached {dst}(?:\s|$)"),
    ("both aperture faces restored", r"ANGEL_GATE closed cause=\S+.*\brestored=true\s+partnerRestored=true(?:\s|$)"),
]
TELEPORT_COMMAND = re.compile(r"\b(?:Teleported\s+\S+\s+to\b|issued server command:\s*/(?:tp|teleport)\b)", re.I)


def check(lines: list[str], legs: int = 2) -> list[tuple[int, str, str]]:
    matched: list[tuple[int, str, str]] = []
    first_break = None
    for leg, (src, dst) in enumerate(zip(DIMS, DIMS[1:]), start=1):
        if leg > legs:
            break
        route = src + " -> " + dst
        patterns = [(label, re.compile(regex.format(src=re.escape(src), dst=re.escape(dst)))) for label, regex in EVENTS]
        seen: dict[str, int] = {}
        last = (matched[-1][0] if matched else 0)
        for n in range(last + 1, len(lines) + 1):
            line = lines[n - 1]
            if first_break is not None and TELEPORT_COMMAND.search(line):
                raise ValueError(f"line {n}: teleport-command feedback after first survival break")
            if patterns[0][1].search(line):
                if seen:
                    raise ValueError(f"line {n}: another opening before previous {route} completed")
                seen[patterns[0][0]] = n
                if first_break is None:
                    first_break = n
                continue
            if not seen:
                continue
            # Packet staging and snapshot logs may race one another across threads;
            # both need to exist before actual transport.
            for label, expectation in patterns[1:]:
                if expectation.search(line):
                    if label == EVENTS[3][0] and any(key not in seen for key, _ in patterns[1:3]):
                        raise ValueError(f"line {n}: actual transfer before destination evidence")
                    if label == EVENTS[4][0] and EVENTS[3][0] not in seen:
                        raise ValueError(f"line {n}: restored before actual native transfer ({route})")
                    seen.setdefault(label, n)
                    break
            if len(seen) == len(patterns):
                matched += sorted((n, label, route) for label, n in seen.items())
                break
        else:
            missing = ", ".join(label for label, _ in patterns if label not in seen)
            raise ValueError(f"{route}: missing {missing}")
    return matched


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("game_log", type=Path)
    parser.add_argument("--one-way", action="store_true")
    args = parser.parse_args()
    try:
        for line_no, label, route in check(args.game_log.read_text(errors="replace").splitlines(), 1 if args.one_way else 2):
            print(f"{line_no}: {route}: {label}")
    except ValueError as error:
        print(f"NOT VERIFIED: {error}")
        return 1
    print("Verified native-transfer log sequence; visual continuity is a separate test.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
