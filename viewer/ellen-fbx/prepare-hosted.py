from pathlib import Path
import re, shutil
base=Path('viewer/ellen-fbx')
p=base/'index.html';s=p.read_text()
assert "model:window.__ellenModel" in s
s=s.replace('model:window.__ellenModel', "texturesReady:materials.filter(m=>m.map).length>0&&materials.filter(m=>m.map).every(m=>m.map.image?.complete&&m.map.image.width>0),model:window.__ellenModel",1)
s=s.replace('加载上传的原始角色 FBX，查看真实网格、材质、骨骼和动画。文件在浏览器本地解析，不会上传到网站。','打开即加载你提供的原始 Ellen FBX、内嵌贴图与攻击动画。也可选择其他本地 FBX；本地选择的文件不会上传。')
s=s.replace('这里将直接展示你上传的 Ellen FBX 原模型。选择文件后，模型会出现在中央视窗；可旋转检查身体比例、头发、武器和骨骼，并逐个播放动画片段。','正在加载网站内置的原始 Ellen FBX 与贴图。完成后自动播放攻击动作；加载失败时仍可选择本地文件。')
s=s.replace('选择 FBX 文件','选择其他本地 FBX').replace('等待导入 FBX。','正在加载原始 Ellen FBX…')
auto="""
// Exact user-provided source; no substitute or regenerated geometry.
if(!new URLSearchParams(location.search).has('local')){
 say('正在加载网站内置的原始 Ellen FBX…');
 loader.load('./assets/ellen-assault-aid.fbx',obj=>{
  install(obj,'Avatar_Female_Size02_Ellen_Ani_Attack_AssaultAid.fbx');
  $('overlay').classList.add('hidden');
 },event=>{
  const progress=event.total?Math.round(event.loaded/event.total*100)+'%':(event.loaded/1048576).toFixed(1)+' MB';
  say('正在加载原始 FBX：'+progress);
 },error=>{
  console.error(error);say('自动加载失败，请点击按钮选择本地 FBX。');
  $('overlay').classList.remove('hidden');
 });
}
"""
a,b=s.rsplit('</script>',1);p.write_text(a+auto+'</script>'+b)
shutil.copyfile(base/'hosted-test.cjs',base/'browser-test.cjs')
(base/'README.md').write_text('''# Ellen original FBX viewer

Public route: https://g2066203208-beep.github.io/mc-studio/ellen-fbx/

The original user-provided FBX loads and plays automatically. Source SHA256: ad0b32e1d7fa153dccf6a8d1ced1b2342a8daff0afb615aacae65face957bed8; 15018592 bytes. This viewer does not claim authorship of the original asset. The source file is unchanged; its four embedded textures are used.

Three.js 0.160.0 is pinned and served same-origin. The texture-preview option disables source game vertex-color masks for normal browser lighting; this is not a reproduction of the original game shaders. Three auxiliary meshes are hidden by default and can be restored. Body framing follows original root motion; full-scene framing remains available. Local file import is retained with ?local, and locally selected files are not uploaded.

Browser verification loads the actual hosted model, checks mesh/bone counts, source animation, decoded textures, pause/resume, hierarchy focus, skeleton/wireframe switches, mobile layout and real touch orbit. This does not certify collision-free animation or physical-phone performance.

Ellen-only releases restore the latest successful complete site artifact, overlay only ellen-fbx/, and verify every unrelated file hash is unchanged before publication. Public checks compare actual HTTPS bytes, then run the same original-model browser test.
''')
p=Path('.github/workflows/deploy-viewer.yml');s=p.read_text()
assert '  ellen-quick:' not in s
quick=r'''  ellen-quick:
    if: github.event_name == 'push' && startsWith(github.event.head_commit.message, 'ellen:')
    runs-on: ubuntu-latest
    timeout-minutes: 15
    steps:
      - uses: actions/checkout@v4
        with:
          fetch-depth: 1
          filter: blob:none
          sparse-checkout: viewer/ellen-fbx
      - uses: actions/setup-node@v4
        with:
          node-version: '22'
      - name: Restore latest successful complete website and overlay only Ellen
        env:
          GH_TOKEN: ${{ github.token }}
        run: |
          set -euo pipefail
          site="$RUNNER_TEMP/ellen-pages"
          mkdir -p "$site" "$RUNNER_TEMP/ellen-proof"
          run="$(gh api "repos/$GITHUB_REPOSITORY/actions/workflows/deploy-viewer.yml/runs?branch=main&status=success&per_page=1" --jq '.workflow_runs[0].id')"
          test -n "$run" && test "$run" != null
          gh run download "$run" --repo "$GITHUB_REPOSITORY" -n verified-complete-pages-site -D "$site"
          test -s "$site/index.html" && test -s "$site/hollow-pines/index.html" && test -s "$site/construction-preview/index.html"
          printf 'ELLEN_SITE=%s\n' "$site" >> "$GITHUB_ENV"
          printf '%s\n' "$run" > "$RUNNER_TEMP/ellen-proof/baseline-run.txt"
          export ELLEN_SITE="$site"
          python3 - <<'PY'
          import os,hashlib,json,shutil
          from pathlib import Path
          site=Path(os.environ['ELLEN_SITE']);proof=Path(os.environ['RUNNER_TEMP'])/'ellen-proof'
          files={str(p.relative_to(site)):hashlib.sha256(p.read_bytes()).hexdigest() for p in site.rglob('*') if p.is_file() and p.relative_to(site).parts[0]!='ellen-fbx'}
          assert len(files)>1000,'Incomplete site baseline'
          (proof/'unrelated-before.json').write_text(json.dumps(files,sort_keys=True))
          shutil.rmtree(site/'ellen-fbx',ignore_errors=True)
          shutil.copytree('viewer/ellen-fbx',site/'ellen-fbx')
          print('PRESERVED_BASELINE_FILES',len(files))
          PY
      - name: Prepare real browser and Chinese screenshot fonts
        run: |
          npm install --prefix "$RUNNER_TEMP/ellen-deps" --no-save --no-package-lock --ignore-scripts playwright-core@1.56.1
          sudo apt-get update -qq && sudo apt-get install -y -qq fonts-noto-cjk
      - name: Test the automatically loaded original FBX in desktop and touch Chromium
        run: |
          set -euo pipefail
          export NODE_PATH="$RUNNER_TEMP/ellen-deps/node_modules"
          export CHROME_BIN="$(command -v google-chrome || command -v chromium || command -v chromium-browser)"
          test -x "$CHROME_BIN"
          python3 -m http.server 8791 --directory "$ELLEN_SITE" > "$RUNNER_TEMP/ellen-proof/http.log" 2>&1 &
          server=$!
          trap 'kill "$server" 2>/dev/null || true' EXIT
          for i in $(seq 1 20); do curl -fsS http://127.0.0.1:8791/ellen-fbx/ >/dev/null && break; sleep 1; done
          node viewer/ellen-fbx/browser-test.cjs http://127.0.0.1:8791/ellen-fbx/ | tee "$RUNNER_TEMP/ellen-proof/browser-result.txt"
          cp /tmp/ellen-desktop.png /tmp/ellen-mobile.png /tmp/ellen-model-report.json "$RUNNER_TEMP/ellen-proof/"
      - name: Require every unrelated file unchanged and exact source model hash
        run: |
          python3 - <<'PY'
          import os,hashlib,json
          from pathlib import Path
          site=Path(os.environ['ELLEN_SITE']);proof=Path(os.environ['RUNNER_TEMP'])/'ellen-proof'
          before=json.loads((proof/'unrelated-before.json').read_text())
          after={str(p.relative_to(site)):hashlib.sha256(p.read_bytes()).hexdigest() for p in site.rglob('*') if p.is_file() and p.relative_to(site).parts[0]!='ellen-fbx'}
          assert before==after,'An unrelated website file changed'
          data=(site/'ellen-fbx/assets/ellen-assault-aid.fbx').read_bytes()
          assert len(data)==15018592 and hashlib.sha256(data).hexdigest()=='ad0b32e1d7fa153dccf6a8d1ced1b2342a8daff0afb615aacae65face957bed8'
          report={'unrelatedFilesUnchanged':len(after),'originalModelHashVerified':True}
          (proof/'preservation.json').write_text(json.dumps(report,indent=2))
          print('ELLEN_ISOLATED_SITE_PROOF',report)
          PY
      - uses: actions/upload-artifact@v4
        if: always()
        with:
          name: ellen-original-model-release-evidence
          path: ${{ runner.temp }}/ellen-proof/
          if-no-files-found: warn
          retention-days: 30
      - uses: actions/configure-pages@v5
      - name: Preserve full verified site for the next isolated publication
        uses: actions/upload-artifact@v4
        with:
          name: verified-complete-pages-site
          path: ${{ env.ELLEN_SITE }}
          include-hidden-files: true
          if-no-files-found: error
          retention-days: 30
      - uses: actions/upload-pages-artifact@v4
        with:
          path: ${{ env.ELLEN_SITE }}
'''
s=s.replace('  build:\n',quick+'  build:\n',1)
old="(github.event_name != 'push' || !startsWith(github.event.head_commit.message, 'werewolf:')))"
new="(github.event_name != 'push' || (!startsWith(github.event.head_commit.message, 'werewolf:') && !startsWith(github.event.head_commit.message, 'ellen:'))))"
assert old in s;s=s.replace(old,new,1)
a=s.index('  deploy:\n');b=s.index('    timeout-minutes: 15',a)
deploy="""  deploy:
    needs: [build, werewolf-quick, hollow-quick, ellen-quick]
    # Exactly one producer can publish the complete website.
    if: >-
      always() && !cancelled() &&
      (
        (needs.build.result == 'success' && needs.werewolf-quick.result != 'success' && needs.hollow-quick.result != 'success' && needs.ellen-quick.result != 'success')
        ||
        (needs.werewolf-quick.result == 'success' && needs.build.result != 'success' && needs.hollow-quick.result != 'success' && needs.ellen-quick.result != 'success')
        ||
        (needs.hollow-quick.result == 'success' && needs.build.result != 'success' && needs.werewolf-quick.result != 'success' && needs.ellen-quick.result != 'success')
        ||
        (needs.ellen-quick.result == 'success' && needs.build.result != 'success' && needs.werewolf-quick.result != 'success' && needs.hollow-quick.result != 'success')
      )
"""
s=s[:a]+deploy+s[b:]
s=s.replace("      - name: Verify Ellen viewer is live after Pages deployment\n        if: needs.build.result == 'success'", "      - name: Verify Ellen viewer is live after Pages deployment\n        if: needs.build.result == 'success' || needs.ellen-quick.result == 'success'",1)
(base/'deploy-viewer.patched.yml').write_text(s)
p=Path('.github/workflows/ellen-public-verification.yml');s=p.read_text()
s=s.replace('vendor/addons/libs/fflate.module.js; do','vendor/addons/libs/fflate.module.js assets/ellen-assault-aid.fbx assets/source.json; do')
s=s.replace('          npm install --prefix', '          sudo apt-get update -qq && sudo apt-get install -y -qq fonts-noto-cjk\n          npm install --prefix',1)
s=s.replace('cp /tmp/ellen-desktop.png /tmp/ellen-mobile.png public-evidence/', 'cp /tmp/ellen-desktop.png /tmp/ellen-mobile.png /tmp/ellen-model-report.json public-evidence/')
(base/'ellen-public-verification.patched.yml').write_text(s)
print('Prepared original FBX auto-load, exact-model browser tests, isolated complete-site publication and public byte/model verification')
