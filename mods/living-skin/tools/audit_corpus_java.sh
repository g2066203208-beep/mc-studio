#!/usr/bin/env bash
# Audit private archive locally with Java 21. No source PNG is published.
set -euo pipefail
if [[ $# -ne 3 ]]; then echo "Usage: $0 skins.zip built-mod.jar private-output.tsv" >&2; exit 2; fi
here=$(cd "$(dirname "$0")" && pwd)
temp=$(mktemp -d)
trap 'rm -rf "$temp"' EXIT
# Work around non-UTF-8 ZIP names. Copy PNG bytes unchanged in source order.
python3 - "$1" "$temp/ascii.zip" <<'PY'
import zipfile,sys
with zipfile.ZipFile(sys.argv[1]) as src,zipfile.ZipFile(sys.argv[2],'w',zipfile.ZIP_DEFLATED) as dst:
    for i,n in enumerate(n for n in src.namelist() if n.lower().endswith('.png')):
        dst.writestr(('Alex_' if n.rsplit('/',1)[-1].startswith('Alex_') else 'Steve_')+f'{i:04}.png',src.read(n))
PY
mkdir "$temp/classes"
javac -cp "$2" -d "$temp/classes" "$here/CorpusAudit.java"
java -Xmx512m -cp "$here/../src/main/resources:$temp/classes:$2" CorpusAudit "$temp/ascii.zip" "$3"
