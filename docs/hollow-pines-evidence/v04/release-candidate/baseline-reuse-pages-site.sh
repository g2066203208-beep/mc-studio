#!/usr/bin/env bash
# Reuse prior verified generated blueprint assets ONLY when non-skin inputs are unchanged.
# Missing/expired artifact or changed source => normal full build, never publish incomplete site.
set -euo pipefail
echo "reused=false" >> "$GITHUB_OUTPUT"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
repo="$GITHUB_REPOSITORY"
if ! gh api "repos/$repo/actions/workflows/deploy-viewer.yml/runs?branch=main&status=success&per_page=10" > "$tmp/runs.json"; then exit 0; fi
while read -r run sha; do
  [ -n "$run" ] || continue
  git cat-file -e "$sha^{commit}" 2>/dev/null || continue
  # Compare every tracked path except skin-only code, assets and CI configuration.
  if git diff --name-only "$sha" "$GITHUB_SHA" | grep -Ev '^(viewer/living-skin/|viewer/werewolf/|viewer/armor-assembly/|viewer/index\.html$|assets/living-skin-corpus/|\.github/workflows/|scripts/reuse-pages-site\.sh$|scripts/actions-queue-cleanup\.py$|docs/ci-queue\.md$)' | grep -q .; then continue; fi
  if ! gh run download "$run" --repo "$repo" -n github-pages -D "$tmp/artifact"; then continue; fi
  [ -f "$tmp/artifact/artifact.tar" ] || continue
  mkdir -p "$tmp/site"
  tar -xf "$tmp/artifact/artifact.tar" -C "$tmp/site"
  # Check essential generated site resources before touching checkout.
  for f in minecraft-buildings/index.html minecraft-buildings/workspace.js minecraft-buildings/prepared/models.json construction-preview/revision.json aero-world/vendor/three.module.js; do
    [ -s "$tmp/site/$f" ] || exit 0
  done
  # Never overwrite current skin sources with old asset data.
  rm -rf "$tmp/site/living-skin"
  cp -a viewer/living-skin "$tmp/site/living-skin"
  # Overlay this independent source-only character viewer without rebuilding unrelated blueprints.
  if [ -d viewer/werewolf ]; then
    rm -rf "$tmp/site/werewolf"
    cp -a viewer/werewolf "$tmp/site/werewolf"
  fi
  if [ -d viewer/armor-assembly ]; then
    rm -rf "$tmp/site/armor-assembly"
    cp -a viewer/armor-assembly "$tmp/site/armor-assembly"
    cp viewer/index.html "$tmp/site/index.html"
  fi
  python3 - "$tmp/site" "$GITHUB_SHA" <<'PY'
import pathlib,re,sys
site=pathlib.Path(sys.argv[1]);rev=sys.argv[2][:12]
for name in ('minecraft-buildings/index.html','minecraft-buildings/builder.html','minecraft-buildings/nbt-view.html','construction-preview/index.html'):
 p=site/name
 if not p.exists():continue
 text=p.read_text()
 for asset in ('workspace.css','workspace.js'):
  text=re.sub(r'(\./'+re.escape(asset)+r')(?:\?v=[^"]*)?',lambda m:m[1]+'?v='+rev,text)
 p.write_text(text)
PY
  mv viewer "$tmp/checkout-viewer"
  mv "$tmp/site" viewer
  echo "reused=true" >> "$GITHUB_OUTPUT"
  echo "REUSE_VERIFIED_NON_SKIN_SITE $run $sha"
  exit 0
done < <(python3 -c 'import json,sys; print("\n".join("{} {}".format(r["id"],r["head_sha"]) for r in json.load(open(sys.argv[1]))["workflow_runs"]))' "$tmp/runs.json")
