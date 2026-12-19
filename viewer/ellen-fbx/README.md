# Ellen original FBX viewer

Public route: https://g2066203208-beep.github.io/mc-studio/ellen-fbx/

The original user-provided FBX loads and plays automatically. Source SHA256: ad0b32e1d7fa153dccf6a8d1ced1b2342a8daff0afb615aacae65face957bed8; 15018592 bytes. This viewer does not claim authorship of the original asset. The source file is unchanged; its four embedded textures are used.

Three.js 0.160.0 is pinned and served same-origin. The texture-preview option disables source game vertex-color masks for normal browser lighting; this is not a reproduction of the original game shaders. Three auxiliary meshes are hidden by default and can be restored. Body framing follows original root motion; full-scene framing remains available. Local file import is retained with ?local, and locally selected files are not uploaded.

Browser verification loads the actual hosted model, checks mesh/bone counts, source animation, decoded textures, pause/resume, hierarchy focus, skeleton/wireframe switches, mobile layout and real touch orbit. This does not certify collision-free animation or physical-phone performance.

Ellen-only releases restore the latest successful complete site artifact, overlay only ellen-fbx/, and verify every unrelated file hash is unchanged before publication. Public checks compare actual HTTPS bytes, then run the same original-model browser test.
