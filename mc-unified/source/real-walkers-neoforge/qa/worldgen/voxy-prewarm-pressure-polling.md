# Voxy 0.6.0 prewarm admission polling

On 2026-12-13 the original JJ Voxy QA save and forest city were not mounted. We
compiled this change against NeoForge 21.1.268 using the unified workspace, and
the existing deterministic 16-heading planner check passed. The change is
source-only and remains behind the existing QA flags.

Previously, a job polled Voxy’s ingest queue and the JVM heap on every active
server tick, including while the sole requested chunk was unlit or not loaded,
or the next ticket was in cooldown. Those ticks cannot produce another
ingest or ticket. Poll admission only at the two points when work can be
submitted. The one-ticket limit, placement order, restart behavior, pressure
thresholds, timeout and cooldown are unchanged. World identity and Voxy
instance liveness are still checked without waiting for an eligible request.

To measure actual impact, use the original JJ Nations QA at the same stationary
camera/heading and exact runtime. Compare admission API calls and per-tick
time during chunk/light waits, then inspect accepted and unresolved totals.
Separate JVM time from background ingest and frame timing. No frame-rate gain
or blue seam fix is established by compilation.
