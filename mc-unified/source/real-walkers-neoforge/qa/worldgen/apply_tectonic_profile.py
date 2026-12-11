#!/usr/bin/env python3
"""Apply a narrow terrain profile to a generated Tectonic JSON/JSONC config."""
import argparse
import copy
import json
import re
from pathlib import Path

PROFILE = Path(__file__).with_name("tectonic-nations-v1.json")
TOKENS = re.compile(r'"(?:\\.|[^"\\])*"|//[^\n]*|/\*[\s\S]*?\*/')
TRAILING_COMMA = re.compile(r'"(?:\\.|[^"\\])*"|,(?=\s*[}\]])')


def parse(text):
    text = TOKENS.sub(lambda m: "" if m[0].startswith("/") else m[0], text)
    text = TRAILING_COMMA.sub(lambda m: "" if m[0] == "," else m[0], text)
    return json.loads(text)


def apply(base, profile):
    updated = copy.deepcopy(base)
    if not isinstance(updated, dict):
        raise ValueError("Tectonic config must be an object")
    for section, updates in profile.items():
        existing = updated.get(section)
        if not isinstance(existing, dict):
            raise ValueError(f"Missing generated Tectonic section: {section}")
        for key, value in updates.items():
            if key not in existing or (type(existing[key]) is not type(value) and not (
                type(existing[key]) in (int, float) and type(value) in (int, float)
            )):
                raise ValueError(f"Unexpected Tectonic field: {section}.{key}")
            existing[key] = value
    return updated


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("generated_config", type=Path)
    cli.add_argument("new_profile_config", type=Path)
    args = cli.parse_args()
    try:
        base = parse(args.generated_config.read_text(encoding="utf-8"))
        result = apply(base, json.loads(PROFILE.read_text(encoding="utf-8")))
        with args.new_profile_config.open("x", encoding="utf-8") as out:
            json.dump(result, out, indent=2)
            out.write("\n")
    except (OSError, ValueError) as exc:
        cli.error(str(exc))


if __name__ == "__main__":
    main()
