# Godone city boundary (editable NeoForge source)

The planner remains common Java. CityChunkBoundary converts the planner’s actual exposed chunk sides into 16-block segments; it does not redraw a bounding rectangle. CityStartupAdapter calls CityBoundaryState automatically when it loads a matching existing layout or publishes a new one. CityBoundaryRenderer renders the first planned city's boundary in the integrated singleplayer client. The test world uses the existing Godone source registration bridge; a full recovered Godone entrypoint should call CityStartupAdapter.register() and register CityBoundaryRenderer once on the physical client.

The first planned city uses minecraft:textures/item/emerald.png from active Minecraft resources. It renders a continuous terrain-following shield using four-block repeat spacing, visible horizontal and vertical scrolling, and a subtle translucent backdrop. Four larger emeralds fit each chunk side, with a gentler distance fade to reduce distracting highlights through overlapping sides. The shield extends by the camera far depth up and down, like the vanilla renderer, with 16-block vertical slices culled by the camera frustum. The first-person QA camera derives a nearby footing from loaded terrain and tilts from the ground to the sky. The prior gray block mockup is disabled unless the developer explicitly activates debug zones. The screenshot helper hides waypoint beams and debug zones during capture without deleting marker records. The original forcefield image is not used. This changes neither the actual world border nor any block. There is no new save, fixed city coordinate, added binary or re-uploaded Minecraft artwork.

Current scope: integrated singleplayer. A remotely connected client would require a validated layout payload before rendering. This module only displays the boundary; existing physical wall planning/placement is separate.

## 领地边界的视觉验收

- **先认出边界，再看图案。** 透明屏障必须沿区块外轮廓连续，上下没有人为封顶；不能退化成零散徽标，也不能靠不透明的灰墙标出边缘。
- **近看不花，远看不丢。** 用大而清楚的原版像素纹样，保留图案间的空隙和对地形的透视；远层图案降对比，避免隔着近侧看到两面重叠的细网格。
- **用真实游戏镜头验。** 贴地斜看、近距离抬头，以及中距离沿边线回看。动态连续但不跳闪；如果只看得见饰物、看不出连成一片的边界，判不通过。
- **外观不代替保护逻辑。** 客户端显示与服务器侧权限或拦截分别验收。
