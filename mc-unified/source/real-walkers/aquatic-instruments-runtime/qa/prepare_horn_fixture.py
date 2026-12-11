"""Prepare a disposable, source-only horn runtime with an existing QA save."""
import argparse
from pathlib import Path
import shutil
import sys

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("qa_save",type=Path,help="existing user-authorized demo save directory")
    p.add_argument("run_directory",type=Path,help="new developer runtime directory, not an existing instance")
    p.add_argument("--name",default="OrchestraHornPracticeQA")
    a=p.parse_args()
    source=a.qa_save.resolve(strict=True)
    target=a.run_directory.resolve()
    if not source.is_dir() or not (source/"level.dat").is_file():
        p.error("expected an existing QA save with level.dat")
    if source==target or source in target.parents or target in source.parents:
        p.error("test runtime and original save must be independent")
    if not a.name or a.name.startswith(".") or not all(c.isascii() and (c.isalnum() or c in "_-") for c in a.name):
        p.error("invalid quick-play save name")
    if target.exists() or target.name=="instance":
        p.error("use a fresh run directory, never the formal instance")
    # Do not follow save symlinks; refuse instead of importing external contents.
    for path in source.rglob("*"):
        if path.is_symlink():
            p.error(f"QA save contains symlink: {path.relative_to(source)}")
    try:
        target.mkdir(mode=0o700,parents=True,exist_ok=False)
        shutil.copytree(source,target/"saves"/a.name,
            ignore=shutil.ignore_patterns("session.lock", "*.jar"))
    except OSError as error:
        print(f"fixture creation failed, no server was started: {error}",file=sys.stderr)
        return 1
    print(f"Prepared '{a.name}' from an existing save. No Minecraft started and no JARs copied.")
    return 0

if __name__=="__main__":
    raise SystemExit(main())
