# CE 6.1.3.1 cold-open investigation

Audited the installed Java client classes with javap on 2026-12-13 UTC. No
rendering change was made on the live Qicheng save.

* GuiPortalRendering.submitNextFrameRendering requires ClientWorldLoader
  initialization and queues one per framebuffer. It resizes the buffer to the
  full main target dimensions, so a caller cannot promise a cheap tiny probe.
* _onGameRenderEnd drains these tasks synchronously on the rendering path.
  The preview temporarily replaces the main framebuffer, and the CE 6.1.3.1
  method restores it on its normal return path, without an exception handler
  around PortalRenderer.invokeWorldRendering. Do not call it during gameplay
  as a speculative asynchronous performance fix.
* The existing server prewarm trial sends real destination chunks, but does not
  prove the destination Iris pipeline was compiled before a portal is visible.
  Measure three independent boundaries on the original QA save: client-world
  ready, destination pipeline built/renderer reload, and first portal render.
  Compare both the worst frame before opening and the opening-to-crossing
  window. A hitch moved into approach time is not a frame-time improvement.
