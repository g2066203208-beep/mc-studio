# Godone: Dwarf City — first built quarter

This is a bounded Minecraft construction fixture, not a complete city or a train operations test. It installs one 13-block-wide masonry viaduct approximately 42 blocks above the underground street, first shops and walkways, two connector towers, and two straight Create tracks running 261 blocks each. The aligned north and south tunnels do not yet connect to the exterior network. The existing excavation and mountain surface are not re-generated.

The construction pass is armed explicitly in the original seed and level only. All target chunks are checked before any writes; the pass halts if a target has less than 25 blocks of cover or would overwrite a block entity. The geometry uses shafts, galleries and chambers as separate types of space, in the spirit of [Wieliczka and Bochnia](https://whc.unesco.org/en/list/32). The central bridge and separate, grade-aligned bore are inspired by the way the [Rhaetian Railway](https://whc.unesco.org/en/list/1276) pairs masonry viaducts with mountain tunnels. No assets are copied from either source.

Next operations: verify the Create rail graph independently and with a train; route from each existing end to an actual exterior portal with a credible curve and grade; fit out stations and connect all public levels. The existing stair tower is an architectural first pass, not a tested elevator or a validated public way.

The Java files are opt-in construction sources. For project builds, copy them into the original Aeroprobe development module's `src/main/java/dev/aeroprobe`; the launch script assumes the original unified client, the existing graphics toolchain, and the single-client lock. Run the audit against the region directory only after the client has saved and shut down.
