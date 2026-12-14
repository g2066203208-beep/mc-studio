# Godone chest workstation: current limits

The production adapter transfers items between an explicitly authorized, ordinary
single vanilla chest and a real Walker's nine-slot pack. The pack persists in
the NPC NBT. The adapter is single-thread server code; it does not open a
player GUI, generate loot, permit locked/blocked/double chests, or infer
permissions from proximity. The caller is responsible for supplying explicit
job permission (deny by default). No autonomous job invokes it yet. Repeated
authorized calls are distinct transactions; callers must not blindly retry an
already completed job.

Single-client operator readiness check: start with
`-Dgodone.qa.workstation=true`; beside the named Walker and an existing chest,
run `/godoneworker probe <walker UUID> <chest position>`. Both must be within
eight blocks of the real operator. The probe checks the NPC's own line of sight
and at most four blocks of reach and reports the adapter's physical result.
`none` does not grant access or move/read out item stacks.

`WorkInventoryCheck` exercises pure count allocation. Existing test-source
`WalkerChestRuntimeQa` separately exercises permission denial, exact TAKE/STORE,
and NPC inventory NBT reload. The runtime fixture places and removes an actual
chest and NPC. Never run it as a read-only check or at an unapproved save
location. It requires a NeoForge runtime with test sources enabled.
