# Voxy on the JJThunder NeoForge QA client

Goal: keep the existing 1.21.1 / NeoForge 21.1.268 stack and measure real Voxy far geometry without raising the base six-chunk vanilla render distance. Distant Horizons is not a substitute for this test. Test only the existing JJ Nations QA save, not the formal instance.

- The original 07:29 footage used llvmpipe (software graphics), no shader pack, six chunks of vanilla view distance, and a 15 fps screen capture. Capture cadence is not game FPS. Neither GPU performance nor shader compatibility follows from these clips.
- [Voxy backport 0.2.7-alpha-1.002](https://github.com/steimerbyte/voxy-neoforge-backport-1.21.1/releases/tag/v0.2.7-alpha-1.002), all variant, SHA-256 `72f7434d0b1a54bfdb5def3adf83279c6dbe46f801fdb542e9cdc861a0e7835c`: native Mesa 25.0.7 llvmpipe GL 4.5 / GLSL 4.50 rejected GLSL 4.60 in the first Voxy vertex shader, before entering the save. The mod was staged and removed only in QA.
- Process-local `MESA_GL_VERSION_OVERRIDE=4.6` and `MESA_GLSL_VERSION_OVERRIDE=460` gave that test a 4.6 context and allowed joining the same JJ world. The CPU renderer had 64-bit shader integers and compute, but no subgroup operations. It is still software rendering; no GPU was added and no system-wide graphics setting was changed. The first Voxy JAR contained mixin JSON files but did not declare them in NeoForge TOML or the manifest; the run showed no Voxy far-geometry evidence. Booting or joining a world is not validation that Voxy renders.
- Targeted follow-up: [Voxy NeoForge 0.6.0](https://github.com/xiaoancute/voxy-neoforge/releases/tag/v0.6.0), SHA-256 `ee147bd4214f076642e146f5c161eb6d708f7b3e5726fbf40fb71f742ef4bd43`, explicitly registers client, Iris, Sable and common hooks; [Forgified Fabric API 0.116.15+2.3.6](https://modrinth.com/mod/forgified-fabric-api/version/C4eskNuR) satisfies its dependency. The existing Sodium 0.8.13 and Iris 1.8.14-beta.1 are kept for this comparison. Voxy config in QA caps its background workers to two and leaves its section distance at 16. No Third-party JAR, raw log, or private world is stored in the repository.

## Real terrain render

The 0.6.0 build loaded the same QA save with its normal Voxy MDIC renderer.
Logged vanilla view distance was still six chunks. After warm-up, Voxy
listed 737 LOD sections and issued nonzero draw counts. The 37.125 s continuous
in-game capture and direct still confirm valley slopes and a cave entrance
in an area that was blue or incomplete in the previous launch-only test.
The config radius of 16 sections is a ceiling (nominally 512 vanilla chunks),
not proof that this much terrain has been ingested or is visible. No shader
pack was active. F3 showed 16 FPS in one later sample; this was not a
repeatable benchmark or a GPU claim.

One known local region file (8 MB, 232 reported decoder failures) was tested
through `/voxy import raw`. The importer said finished but failed to
decode with a null block-state codec; do not count this as imported.
Ordinary in-game chunk ingestion and cached LOD rendering continued.
Use bounded in-game traversal of already generated regions for cache
population until an unmodified, compatible importer works.
