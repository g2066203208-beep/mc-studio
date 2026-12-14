# Dwarf original-assets shield witness

Client-side appearance witness for the active original world. The anvil is projected from the resource manager's active Minecraft model, including inherited geometry and UVs. Alpha remains transparent outside the silhouette. The renderer invalidates the generated layer after asset reload. No copper backing or bundled game asset.

Add a temporary dwarf-visual-witness.edges file to the target world's data directory using the existing exterior-edge format and faction_dwarf_anvil for each face. The witness flag adds this display data only. It does not alter territory ownership, spawn policy, or monster entry checks. The existing cities are unchanged. The referenced run script additionally expects Iris shaders disabled before opening the current client. All probes share the single-client lock.

These source snapshots belong to the aeroprobe integrated-world harness and are not an independent mod. Copy the named Java probe sources to the harness source set when restoring the scene.
