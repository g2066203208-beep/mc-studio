# Heaven: CE selected as the traversal backend

Decision: let Immersive Portals CE handle the live paired dimensional aperture,
while our mod owns the Heaven dimension, angel eligibility, opening the real
cloud pane, gate lifecycle, and fallback safety outside the CE seam.

Known NeoForge 1.21.1 dependency:
[Immersive Portals CE 6.1.3.1](https://github.com/UpperMoon0/ImmersivePortals/releases/tag/v6.1.3.1),
mod ID `immersive_portals_core`. It is not bundled. When that exact version
is already installed, it is now the default in source. With no verified CE
dependency installed, the older native path remains available for development
and is not a seamless release. The explicit JVM option
`-Dangelgate.ceBackend=true|false` still selects a QA override. A CE API
failure does not silently teleport the player through the native route.

The distinct `-PqaCeFlightStart` switch prepares flight in the QA world but
does not pick a backend, so the new default can be tested without forcing it.
The open gate log distinguishes `installed-verified-default` and
`explicit-override`. Not yet a release change: reverify real pane, one opening,
arrival, shader frame pacing, reverse travel, and real paired Sable plane
physics before updating a production world. Voxy's JJ terrain cache is
independent; both renderers together need their own opt-in test.

## QA repro with the default setting

The CE 6.1.3.1 dependency and Complementary Reimagined r5.10 loaded without
the backend override. A cold input overlapped shader warmup. After the
flight check was corrected, the aiming shot still failed to open the pane.
There is no backend-selection-by-aperture or dimensional transition log
for this run; it is not a seamless-travel pass. Prior recorded tours are
not reused as new evidence. The existing CE QA world saved normally,
and the production save/mod installation was not changed.
