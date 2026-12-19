# Ellen FBX Viewer

Hosted route: https://g2066203208-beep.github.io/mc-studio/ellen-fbx/

Open the page and choose the original `Avatar_Female_Size02_Ellen_Ani_Attack_AssaultAid.fbx` from your device. The FBX is parsed locally in the browser and is not uploaded to this repository.

The page provides orbit/zoom, front/side/back/top views, object hierarchy, mesh/vertex/bone counts, skeleton helper, wireframe display, and animation clip playback controls.

The Pages workflow has a dedicated isolated `ellen:` release path. It restores the last verified complete Pages artifact, overlays only this viewer route, runs a Chromium/WebGL smoke test, deploys, and verifies the public route returns HTTP 200.

The smoke test verifies the viewer shell and WebGL startup. It does not certify the user's FBX animation or skinning quality; those require loading and visually inspecting the supplied asset.
