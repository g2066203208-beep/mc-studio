# Seamless Aviation R33 source build

This candidate was built in a fresh class directory with Java 21. It compiles 63 portal-rendering, handoff and QA Java inputs instead of layering changed classes over R32. The unrelated modules/resources still come from the pinned Real Walkers base JAR (SHA-256 `0bd341db19bfac6f7aedf6520cc521c525828c7c0d80c6b12221eac24ddae41c`). This is not a repository-wide clean rebuild of unrelated modules, and not a released build.

- GitHub checkpoint: `e25d84d419e4fae73e39a578fafc9213ed608cf7`.
- Apply latest scoped changes to the lab, rider state, destination scene codec and passive renderer, including the world-down rotated-deck support test patch `0fb7ab1fbf1d2c466e5b027e1a5db2556f4fba4c`.
- Verified runtime dependencies: NeoForge 1.21.1 environment, Sable 2.0.6 and the existing Iris runtime (shaders disabled in this run).
- Six source-build tests passed: width/address, aperture priority, optional attachment guard, hull clearance, hull span, and deck seam continuity.
- Game acceptance still requires one clear recording of the 40×40 opening looking down into the real Overworld, walking to the 37-block Sable test craft, boarding naturally, and following the same craft through before the final build can ship.

```text
Source bytes:
69 source-inputs.sha256
f5c33e07b01583f63e457a81c3c78fdfe33f74fde3e7ad4894dd9f3ce51416c5
e73dff68108394ece4903601298133d2e5f512342da70e10590750b834756e23  source-inputs.sha256
6e2605d6db24513419bf5e22bc02495e93e07680fa3ae3d4e42efe07bc5ec300  resources/META-INF/neoforge.mods.toml
```
