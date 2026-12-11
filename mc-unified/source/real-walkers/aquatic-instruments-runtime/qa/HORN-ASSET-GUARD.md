# Horn resource preflight

Before starting the horn's score clock, the client requires a playable weighted event and its individual Ogg resource for each MIDI pitch 34–77. The first unavailable pitch is named in the action bar; the instrument does not arm, and trace mode records `AQUA_HORN open-refused missing-midi=N`. This avoids silent, falsely gradeable practice when a resource pack is incomplete. Presence does not prove successful decoding or audible output.

Regression: all 44 slots accepted and missing first, middle, and last slots rejected; the input, guide, and performance checks also passed. Client code compiled against NeoForge 21.1.268 APIs. No Minecraft instance was opened for this check. Real audio, malformed assets and active pack reload still require client validation.
