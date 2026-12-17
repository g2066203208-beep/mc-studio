# Shallow-checkout history dependency audit

Audit date: 2026-12-17 (Asia/Shanghai).

Status: **read-only compatibility review; candidate not applied to the production workflow.** During this review the coordinating agent confirmed that existing Pages run [49949672394](https://github.com/g2066203208-beep/mc-studio/actions/runs/49949672394) passed Checkout viewer and continued building. This audit did not cancel, restart or dispatch a run, or change production scripts. Preserve the candidate and these findings for a later decision.

## Conclusion

No mandatory dependency on complete **main ancestry** was found in the inspected project-owned build and verification call graph. The proposed depth-1 checkout is compatible with the snapshot operations actually used, subject to a real end-to-end shallow-run validation before adoption.

This is **not** a demonstrated end-to-end shallow build pass or a timing guarantee. The full-build fallback still executes a separate construction-library fetch without a depth limit:

    library_commit="$(git ls-remote origin refs/heads/construction-library | awk 'NR == 1 {print $1}')"
    git fetch --no-tags origin "$library_commit"
    git archive FETCH_HEAD blueprints | tar -x -C "$snapshot_dir"

These commands are in scripts/prepare-blueprint-site.sh at source lines 96, 146 and 147. They obtain the required branch revision themselves, so its absence from the initial depth-1 checkout is not inherently an object-missing blocker. However, the fetch has neither --depth=1 nor an object filter. It can request additional reachable construction-library history; its byte count and duration were not measured here. Reducing the initial checkout alone does not bound this later transfer.

## Revisions and candidate scope

Repository source was read with GitHub fetch_file pinned to:

- **95d5c2eb40a17af156567bf7059fcfaae48efa58** for the current workflow call graph.
- **b6b9c0559430da2c5eb201820f8207ee3eb55348** for the six Java classes which the workflow itself downloads from that immutable revision.

The local baseline/candidate deployment YAML and reuse shell script were compared. The workflow diff changes only the build job checkout depth: push events whose head-commit message begins with **hollow-pines:** receive depth 1; other build invocations retain depth 0. The existing werewolf-quick job downloads Pages artifacts and Contents API files rather than using this checkout, and is unchanged.

The local test_release_fix.py was read, not rerun by this auditor. The assertions cover actual local shallow repositories, one-shot baseline fetching, HEAD preservation, conservative fallback, and unchanged workflow structure.

SHA-256 of reviewed files:

| File | SHA-256 |
| --- | --- |
| deploy-viewer.yml | b4809d1e42f8b16aa212e8ec3db0ebd15d738ad717118d79da6b04528027669e |
| reuse-pages-site.sh | 3f17e3a126e375c3cec70b3ce4b477b82a1c04ceaf587b9791d40bcafbc69e10 |
| baseline-deploy-viewer.yml | 135810ec89488bff4c9f5add2a86d86ddd0237f96bca39207140c355438ffc96 |
| baseline-reuse-pages-site.sh | 6b8f100686760a20cf2a34862c7609e4fd8f136aca7226e659603024c9f82dd3 |

## Actual Git commands and dependencies

| Location | Actual operation | History requirement / finding |
| --- | --- | --- |
| Candidate reuse script | git cat-file -e "$sha^{commit}" | Requires that exact baseline commit object, not ancestry. |
| Candidate reuse script | git rev-parse --is-shallow-repository | Reads repository state; no parents or tags needed. |
| Candidate reuse script | git fetch --no-tags --depth=1 origin "$sha" | At most one validated 40-hex baseline fetched when absent in a shallow checkout. Does not switch HEAD. |
| Candidate reuse script | git diff --name-only "$sha" "$GITHUB_SHA" | Two-endpoint tree comparison, not merge-base or three-dot comparison. Complete ancestry is unnecessary when both snapshots exist. |
| scripts/prepare-blueprint-site.sh | git ls-remote origin refs/heads/construction-library | Resolves the remote branch independently of local refs. Requires remote access. |
| Same script | git fetch --no-tags origin "$library_commit" | Obtains selected construction-library commit itself. **No depth bound: possible later transfer/time cost.** |
| Same script, immediately after fetch | git archive FETCH_HEAD blueprints | Requires fetched commit/tree, not ancestry traversal. Uses its own immediately preceding fetch, not the reuse script's old FETCH_HEAD. |
| Inline revision stamping and Hollow Pines scripts/build.mjs | GITHUB_SHA environment variable | Uses the workflow revision string. No git describe, tags, or ancestry lookup. |

No git log, git describe, git merge-base, git rev-list, git show HEAD^, ancestry-range changelog generation, or implicit checkout of a previously available local branch was found in the inspected project-owned scripts.

## Inspected full-build call graph

The following fixed-revision sources were reviewed for Git/history references, command execution, indirect imports, and asset sources.

### Blueprint preparation

- scripts/prepare-blueprint-site.sh
- scripts/aeroworld-audit-assets.py
- scripts/build_modern_convenience_store.py
- scripts/build-nbt-library.mjs
- scripts/test-nbt-library.mjs
- scripts/build-blueprint-mods.mjs
- viewer/aero-world/prepare-models.cjs
- viewer/aero-world/showroom-render-test.cjs
- viewer/aero-world/gallery-cover-test.cjs
- viewer/aero-world/workspace-test.cjs
- viewer/aero-world/gallery-public-test.cjs
- viewer/aero-world/gallery-preview-test.cjs
- viewer/aero-world/gallery-mobile-layout-test.cjs
- viewer/aero-world/voxel-editor-test.cjs
- viewer/aero-world/showroom-catalog.mjs
- viewer/aero-world/builder-core.mjs
- viewer/aero-world/nbt-reader.mjs

The generators read current tracked NBT, JSON, manifests and imported source. They do not recover those inputs from older local Git revisions. Original Minecraft/mod archives are downloaded from current lock metadata and verified by hash/size, independently of checkout depth.

The two known-good construction preview files at revision **96080f67bb1a0cd8f988ffbbb525685a15e42072** are downloaded using raw.githubusercontent.com URLs. That immutable revision need not exist locally. Later construction-library refresh/snapshot operations are listed separately above.

### Living Skin and Werewolf

- viewer/living-skin/import-fixture.py
- viewer/living-skin/publish-corpus.py
- viewer/living-skin/evidence.py
- viewer/living-skin/prepare-review.py
- Its actual dynamic imports: auto-draft.py, full-audit.py, priority_repair.py, merge_priority.py
- viewer/living-skin/Generate.java
- viewer/living-skin/CorpusPreview.java
- viewer/living-skin/ExpandCorpus.java
- viewer/living-skin/AnimationGate.java
- viewer/living-skin/browser-test.cjs
- viewer/werewolf/browser-test.cjs
- Six externally pinned Java inputs: SkinCore, ContinuousEye, AutoEyes, ManualEyes, SurfaceMotion, CorpusEyes

The corpus publisher reads all 50 current tracked assets/living-skin-corpus/part-*.bin chunks. A depth-1 checkout must still contain the complete current working tree; no sparse-checkout proposal was reviewed.

Pinned Java sources/resources at **b6b9c0559430da2c5eb201820f8207ee3eb55348**, the reviewed-eye TSV at **c2e9b74c4fea31837e79b1a6110c26fc36b7af08**, and evidence artifact run **48368665321** are fetched by URL or the artifact action. They remain external availability dependencies, not local-history dependencies.

### Hollow Pines and npm

Current local Hollow Pines package.json, package-lock.json, build scripts and tests were scanned. scripts/build.mjs reads installed package files and current source, sets release identity from GITHUB_SHA or a source-content hash, and does not execute Git. Project build/test commands require neither ancestor commits nor tags.

A fixed-revision request for repository-root package.json returned GitHub 404. No root package script was found in that revision to supply a project-owned prepare/postinstall history hook. Third-party registry package lifecycle scripts were not independently audited; their installation behavior is unchanged by this candidate.

## Conservative reuse behavior

The reuse whitelist does **not** include viewer/hollow-pines/. A real Hollow Pines source change against a successful Pages baseline therefore rejects artifact reuse and executes the complete existing build. This protects against deploying an old game from an unrelated artifact, and means this candidate is not a game-only fast publishing path.

A missing/invalid baseline, failed one-shot baseline fetch, failed snapshot diff, or absence of a suitable artifact leaves reused=false. That means a full **build**, not an unshallow/full-history fetch.

Only one missing baseline is fetched, even though ten successful runs may be listed. If that fetch fails or the fetched run is unsuitable, subsequent missing commits are skipped. This can reduce reuse frequency but does not silently replace current game sources.

## Validation required before later adoption

1. Use a genuinely fresh depth-1 checkout for an actual hollow-pines: push. Verify HEAD equals GITHUB_SHA before/after baseline recovery and record initial transfer size/time.
2. Validate both branches: an actual Hollow Pines change must keep reused=false and execute the complete build; a compatible unchanged snapshot may reuse only after a successful two-tree comparison.
3. Exercise real construction-library resolution/fetch/archive in that shallow checkout. Record selected SHA, complete blueprint catalog, and later fetch transfer/time. Initial shallow checkout alone does not prove a bounded or faster overall workflow.
4. If construction-library fetch is later changed to --depth=1, treat that as a separate implementation change. Compare git archive FETCH_HEAD blueprints, all required NBT/metadata/cover files and the full same-origin fallback catalog against the current full-fetch output.
5. Preserve blueprint, Living Skin, Werewolf, Hollow Pines and live-site verification. This candidate does not authorize skipping existing gates or replacing failures with artifact contents.
6. Keep explicit failures for unavailable immutable URLs, expired evidence artifacts, package/network errors and actual browser errors. None is proven fixed by checkout depth.
7. Confirm non-Hollow pushes/manual dispatch retain depth 0 and existing no-cancel concurrency behavior is unchanged.

## Primary source links

- [Fixed deployment workflow](https://github.com/g2066203208-beep/mc-studio/blob/95d5c2eb40a17af156567bf7059fcfaae48efa58/.github/workflows/deploy-viewer.yml)
- [Fixed blueprint preparation](https://github.com/g2066203208-beep/mc-studio/blob/95d5c2eb40a17af156567bf7059fcfaae48efa58/scripts/prepare-blueprint-site.sh)
- [Fixed reuse script](https://github.com/g2066203208-beep/mc-studio/blob/95d5c2eb40a17af156567bf7059fcfaae48efa58/scripts/reuse-pages-site.sh)
- [Fixed corpus publisher](https://github.com/g2066203208-beep/mc-studio/blob/95d5c2eb40a17af156567bf7059fcfaae48efa58/viewer/living-skin/publish-corpus.py)
- [Fixed Hollow Pines builder](https://github.com/g2066203208-beep/mc-studio/blob/95d5c2eb40a17af156567bf7059fcfaae48efa58/viewer/hollow-pines/scripts/build.mjs)

