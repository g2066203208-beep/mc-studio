# Heaven aperture light (receiver-side QA)
Driving goal: stand in Overworld and see light from Heaven change the brightness and color of actual ground, walls and the avatar, not only see gold in the portal texture. This is not a shipped render feature.
 
The Java transport evaluator defines the geometry: from an Overworld surface, aim toward the transformed destination light direction; only rays hitting the open rectangle on the receiving side can contribute. Check the real receiver occluder segment, surface normal, partial illumination near the aperture edge and maximum reach. A closed opening contributes zero. The unit test covers shut, open, outside, unmapped side, shadow, angle, rotated aperture and range. No client light, shader injection, Minecraft light blocks, sun substitution or decorative light beam are installed by this commit.
 
Next integration needs an actual receiver-side lighting pass, not another shader drawing only into CE's destination framebuffer. Sample destination lighting separately from the Overworld sky; cast local occlusion from receiver to aperture using scene geometry; fold illumination into the receiver's render before tone mapping without modifying chunks. Keep the existing Overworld sun and weather. Test with a fixed camera in Overworld, original shader pack and unchanged exposure: closed/open/closed; lit ground and wall vs outside projected footprint, then a solid blocker, then a visible moving player. Check CE portals don't contaminate other frames; no light leaks behind walls or stuck after close. A warm color by itself is not an acceptance signal; compare actual receiver pixels and keep the fixed camera outside the portal. For a high/small aperture verify intended range and footprint separately rather than brightening the entire world.


## Loaded-block occlusion in the actual game

The receiver probe now uses Minecraft's block traversal and each loaded block's
occlusion shape, rather than the numerical test callback. Rays only read the
receiver world and are capped at 32 blocks; absent chunks stop a test ray, and
the sampling does not request chunks. The probe itself is opt-in via
`-Dangelgate.lightOcclusionQa=true` and only registers its usable command for
an operator in the Overworld of the existing integrated QA save.

With Complementary still enabled, the command tested a local aperture
fixture at (8.5,319.125,8.5), point on the floor at (8.5,314,8.5), and a receiver
beside the opening. In the actual game, the coefficient was positive (1.0)
through the clear path, zero with a real placed stone at (8,316,8), and 1.0
after restoring that position to air. Off-axis and closed controls remained
zero. The test coordinates are a diagnostic, not a claimed real lit portal.
The full compile, source-client run and save/exit passed, with the formal
save left unchanged. This does not modify any framebuffer or pixel yet.

Rendering needs an explicit supported receiver path. An Iris-specific
integration needs to consume source-world depth and normal data before tone
mapping (see the [Iris composite pass contract](https://github.com/IrisShaders/ShaderDoc/blob/master/passes/composite.md));
do not assume each pack's color attachments have identical formats. The
pinned CE portal render-context API exposes nested rendering state; the
receiver pass must not run in nested destination renders. Do not substitute
the existing Veil point-light halo or an unshadowed sphere for this aperture
effect. For long-range/wide apertures, replace per-pixel CPU block rays with
bounded receiver-side shadow data rather than raising the probe cap.
