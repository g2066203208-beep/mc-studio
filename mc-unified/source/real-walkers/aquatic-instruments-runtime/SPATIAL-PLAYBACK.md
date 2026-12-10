# Spatial instrument playback preview (0.3)
The existing 13 registered handheld items each play a short preview loop. A
sound instance is bound to each observed player, not to the world coordinates
of the first note. At most eight nearby instances play, with linear attenuation,
and voices stop when the item is put away or the level changes. No Master/Players
volume is overridden outside temporary QA. The game continues to use separate
visual pose code; the samples do not change item attack behavior.

The 18 instrument banks are carried as compressed assets without preloading.
Game playback events use streaming mono Vorbis cues; not all 18 instruments
are registered as usable items. The rhythm pad is a preview pattern, not manual
kit drumming. Manual drums, wood guitar, violin, cello and handpan are separate
unfinished item integrations. Current observers start independently; do not
claim a network-synchronized orchestra or sheet music input. Sound position
and actual multiplayer memory use are distinct from asset size.

Generate the resource staging folder with
`aquatic-art/build_minecraft_performances.py <compact input> <staging directory>`.
The compact input comes from `aquatic-art/build_compact_audio.py` plus recorded
recorder, grand preview assets and the original theremin cue documented in
`aquatic-art/AUDIO-SOURCE-PLAN.md`. Give the resulting staging directory to
`AQUATIC_MINECRAFT_AUDIO` when running `mc-unified/bin/build-aquatic-instruments.sh`.
Third-party audio source and credit files are carried in the game resource
folder, and the public source checkpoint tracks reproducible code rather than
checking raw audio libraries or private logs into Git.

## Runtime acceptance and performance scope
Single-client NeoForge 1.21.1 in the unified instance: grand, alto sax (off-hand),
and portable electronic keys each emitted one start, followed moving Dev with
an active sound-engine source, then stopped when unequipped. The null output
device ran the actual stream engine, but this does not certify spatial acoustics
on two live clients. QA restored the original master setting; the installed
instance intentionally retains its original zero master volume.
The installed SHA-256 is
`d57bd49e524a8d856ab18314b518e3bffa1d77936e1645c83e4c62bbfa4b0f2d`.
Jar size: 10,883,028 B. Verified active performance cues are 44.1 kHz mono.
Vanilla Channel queues four nominal one-second buffers. At eight 16-bit mono
voices this is 2,822,400 B (about 2.69 MiB) of nominal queued PCM, not a
whole-game working-set measurement. Decoder overhead, transition allocations,
and multiplayer frame time are unmeasured. Keeping up to eight voices is a
policy limit, not evidence that eight live performers were already tested.
