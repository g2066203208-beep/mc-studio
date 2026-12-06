#!/usr/bin/env bash
# Stage a NEW, isolated NeoForge client. Never overwrite an existing Dot instance.
set -euo pipefail
repo="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
if [[ $# -ne 1 || "$1" != /* || -e "$1" || -L "$1" ]]; then
  echo "Usage: $0 /absolute/path/to/NEW-instance" >&2
  exit 2
fi
root="$1"
mc=1.21.1
neo=21.1.262
java -version 2>&1 | grep -E 'version "21([.]|")'
mkdir -p "$(dirname "$root")"
mkdir "$root"
tmp="$(mktemp -d)"
trap 'rm -rf -- "$tmp"' EXIT
export RUNNER_TEMP="$tmp"
# Existing repository source: verifies upstream Modrinth hashes and Mojang client SHA1.
python3 "$repo/viewer/rpms/tests/download-official.py"
official="$tmp/rpms-official-mods"
mkdir -p "$root/versions/$mc" "$root/mods"
cp "$official/minecraft-1.21.1.jar" "$root/versions/$mc/$mc.jar"
python3 - "$root" "$mc" <<'PY'
import hashlib,json,pathlib,sys,urllib.request
root=pathlib.Path(sys.argv[1]); mc=sys.argv[2]
def get(url):
    with urllib.request.urlopen(url,timeout=90) as r: return r.read()
manifest=json.loads(get('https://piston-meta.mojang.com/mc/game/version_manifest_v2.json'))
v=next(x for x in manifest['versions'] if x['id']==mc)
data=get(v['url'])
assert hashlib.sha1(data).hexdigest()==v['sha1'], 'Mojang version JSON hash mismatch'
(root/'versions'/mc/(mc+'.json')).write_bytes(data)
(root/'launcher_profiles.json').write_text(json.dumps({'profiles':{},'settings':{},'version':3}))
PY
url="https://maven.neoforged.net/releases/net/neoforged/neoforge/$neo/neoforge-$neo-installer.jar"
curl --fail --location --retry 3 --max-time 180 "$url" -o "$tmp/installer.jar"
curl --fail --location --retry 3 --max-time 60 "$url.sha1" -o "$tmp/installer.sha1"
expected="$(awk '{print $1; exit}' "$tmp/installer.sha1")"
[[ "$expected" =~ ^[a-fA-F0-9]{40}$ ]]
printf '%s  %s\n' "$expected" "$tmp/installer.jar" | sha1sum -c -
(cd "$tmp"; timeout 900 java -Djava.awt.headless=true -jar installer.jar --installClient "$root") 2>&1 | tee "$root/neoforge-install.log"
test -s "$root/versions/neoforge-$neo/neoforge-$neo.json"
# Third-party artifacts are fetched at runtime, never committed or redistributed.
for name in create aeronautics sable; do
  cp "$official/$name-1.21.1.jar" "$root/mods/"
done
# Build our independent NPC only. Do not install the historical shared reme_studio jar.
(cd "$repo/mods/npc"; bash gradlew build --no-daemon --console=plain)
npc="$repo/mods/npc/build/libs/reme_npc-0.6.7-dev.jar"
test -s "$npc"
cp "$npc" "$root/mods/"
python3 - "$root" "$neo" "$official/versions.json" <<'PY'
import hashlib,json,pathlib,sys,tomllib,zipfile
root=pathlib.Path(sys.argv[1]); neo=sys.argv[2]
profile=json.loads((root/'versions'/('neoforge-'+neo)/('neoforge-'+neo+'.json')).read_text())
assert profile['inheritsFrom']=='1.21.1', 'Wrong Minecraft version'
seen=set(); inventory=[]
for jar in sorted((root/'mods').glob('*.jar')):
    with zipfile.ZipFile(jar) as z:
        metadata=tomllib.loads(z.read('META-INF/neoforge.mods.toml').decode())
    ids=[m['modId'] for m in metadata['mods']]
    assert ids and not seen.intersection(ids), 'Duplicate top-level Mod ID: '+str(ids)
    seen.update(ids)
    inventory.append({'filename':jar.name,'mod_ids':ids,'sha256':hashlib.file_digest(jar.open('rb'),'sha256').hexdigest(),'dependencies':metadata.get('dependencies',{})})
assert 'reme_npc' in seen and 'reme_studio' not in seen, 'Incorrect NPC jar'
sources=json.loads(pathlib.Path(sys.argv[3]).read_text())
for item in sources['mods']:
    item.pop('filename',None)
sources['client'].pop('filename',None)
report={'minecraft':'1.21.1','neoforge':neo,'java':21,'status':'staged-installation-only','runtime_tested':False,'mods':inventory,'upstream':sources}
(root/'install-report.json').write_text(json.dumps(report,indent=2))
print(json.dumps(report,indent=2))
PY
echo "Isolated staging complete: $root"
echo "No existing instance, saves, launcher account or config was changed. Runtime launch remains separate."
