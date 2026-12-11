# JJThunder live terrain flyover, round 14

Existing **JJ Nations QA**, seed 162601. Minecraft 1.21.1, NeoForge 21.1.268,
with [JJThunder To The Max 0.4.0](https://modrinth.com/mod/jjthunder-to-the-max/version/0.4.0).
Terrain footage is from the real client, not a generated map, and no shader pack
was selected. The 32.133s continuous 1280×720 flyover starts after a single
controlled camera position at X700.5/Y1760/Z970.5. It moves and turns in spectator
mode, finishing at approximately X711.4/Y1782.5/Z1038.9. An earlier placement
using a heightmap lookup in an unloaded chunk was refused; it did not place a block,
and the final flyover begins after a direct QA camera position and a short load wait.

The local pass inspected 289 loaded chunks, with 362 observations in the regional
window. The read-only archive went from 1460 to 1552 unique chunks; the saved NBT
independently confirms 1552. The replay returned one candidate (X824/Z1112), zero
regional corridors and no constructed cities. The local lowest relatively flat
dry sample remains X888/Y1565/Z1016; it is not a certified city site. The high
ridge and short render distance remain visible in the footage. One generation log
reported vanilla large-dripstone writes beyond a generating chunk boundary;
this was not investigated in this presentation run.

The test save shut down normally, the production save hash was unchanged, and the
survey placed no blocks. This is neither new NPC gameplay nor a performance or
shader certification. The next route test should use a new lower observation
window rather than repeat the same summit pair. Maintain the 480-block separation
and existing safe grade rules: a site only becomes part of the network once its
real terrain and corridor are verified.
