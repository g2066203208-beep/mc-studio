# Original FBX verification

Source SHA256: ad0b32e1d7fa153dccf6a8d1ced1b2342a8daff0afb615aacae65face957bed8
7 meshes; 270 Three.js bone objects; 1 clip Take 001, duration 1.0166666507720947 seconds; four embedded 2048x2048 diffuse textures.

The original upload was loaded in local Chromium using an offline module harness. Model rendering, front/side/back views, hierarchy focus, wireframe and skeleton toggles, pause/resume and 390px mobile overflow passed. No page/console errors; FBX loader warns about unsupported original material types/3dsMax parameters. Preview ignores game vertex-color masks; original rendering can be toggled. Three helper meshes are hidden by default, not removed. Camera follows original root motion; all scene mode remains available. This is not validation of the source game shader or collision-free motion.
