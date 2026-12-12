"""Select one scoped repair from a closed native Voxy snapshot, without editing it."""
import argparse
from pathlib import Path


def section_key(lod, x, y, z):
    width = 32 << lod
    return (lod << 60) | (((y // width) & 255) << 52) | (
        ((z // width) & 0xFFFFFF) << 28
    ) | (((x // width) & 0xFFFFFF) << 4)


def select(keys, origin, surface_y, candidates):
    """A known coarse section is a prerequisite, not proof of rendered terrain."""
    for cx, cz in candidates:
        distance = max(abs(cx - origin[0]), abs(cz - origin[1]))
        if not 10 <= distance <= 72:
            continue
        x, z = cx * 16 + 8, cz * 16 + 8
        # LOD0 presence only proves the region container exists, not that
        # every column is correct. Prefer skipping uncertain data to replacing it.
        if section_key(0, x, surface_y, z) in keys:
            continue
        if any(section_key(l, x, surface_y, z) in keys for l in range(1, 5)):
            return cx, cz
    return None


def coordinate(raw):
    try:
        x, z = map(int, raw.split(','))
        return x, z
    except ValueError as err:
        raise argparse.ArgumentTypeError('coordinate must be chunkX,chunkZ') from err


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('signature', type=Path, help='fresh VoxyCacheReplaySignature output')
    parser.add_argument('--origin', type=coordinate, required=True)
    parser.add_argument('--surface-y', type=int, required=True)
    parser.add_argument('--candidate', action='append', type=coordinate, required=True)
    args = parser.parse_args()
    keys = {int(row.split()[0], 16) for row in args.signature.read_text().splitlines() if len(row.split()) == 2}
    pos = select(keys, args.origin, args.surface_y, args.candidate)
    if pos is not None:
        print(*pos)


if __name__ == '__main__':
    main()
