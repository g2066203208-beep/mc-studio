# Godone native flat trade-road pedestrians

Compile the main Godone city sources and renderer in every host profile, including wagon-only and ordinary starts. The existing development host mod constructor calls the following unconditionally (the renderer only on the physical client), before any conditional QA modules:

```java
dev.realwalkers.city.FlatRoadPedestrian.register(modBus);
if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient())
    RoadNpcRenderer.register(modBus);
```

The optional city preview stays a separate call to `GodoneCityPreview.register()`. Never hide a persistent entity type behind preview or recorder build switches. `-Dgodone.flatRoadPedestrians=true` still opens the verified road feature and records the world preference; `false` temporarily pauses simulation without removing the entity registry or preference. Routes require the real saved gate and road completion markers. Godone's built-in type uses native navigation, separated lanes, and nearby-player activation, with no forced road chunks and no NPC teleport.

Identity recovery is disabled unless a local operator explicitly supplies the two missing original IDs and last valid road columns after a full saved-entity audit. The dedicated local proof directory contains `restore-verified-pair.tsv` with profile, original UUID, X and Z per line. It refuses mismatched stable UUIDs, duplicates, unexpected profiles, inaccessible route cells and UUID collisions. Existing verified identities are left intact. A successful native save/flush is required before the request is consumed. Normal deaths are not automatically reset by recovery. No save data or identity lists are part of this source archive.

QA only: `-Dgodone.flatRoadPedestrians.proof=/tmp/<case>` with `flat-pedestrian-shot.request` waits for a real unobstructed gameplay frame and photographs an already-loaded nearby route using only the existing player's camera. `stop-flat-pedestrians.request` cleanly stops the same client. Optional `-Dgodone.flatRoadPedestrians.shaderProof=true` requires the public Iris API to report an active shader on any captured frame; it does not install or modify Iris.

Verified: two native NPCs walked toward each other and passed each other locally; after a legacy optional-profile data loss, the same two UUIDs and skin indices were recovered and read back from the save after a clean stop, with no third NPC. These checks do not prove the entire route, custom player blinking, or stable shader performance.