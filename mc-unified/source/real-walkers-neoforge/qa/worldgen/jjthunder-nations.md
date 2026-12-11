# JJThunder 国家主世界（选定）

用户已选 JJThunder；Tectonic 预设保留为历史方案，不继续比选，也不叠装。
锁定作者公开的 [JJThunder To The Max v0.4.0](https://modrinth.com/mod/jjthunder-to-the-max/version/0.4.0)，
Minecraft 1.21.1，`pack_format=48`。使用独立新世界的数据包，不覆盖原世界或转载原作者压缩档。

- 文件：`JJThunder_To_The_Max_1.21.0-1.21.1_v0.4.0.zip`
- SHA-256：`cb8a4ae6346a951992e028372603e46742c2538224bfd454a96f15c6f1f37475`
- 已查官方归档覆盖主世界 dimension / dimension_type / noise_settings。海平面 63，生成区间 [-64, 2032)，共 2096 格。未实机生成，不能保证实际效率或航空学/光影兼容。

## 首轮地图规则

1. 地形仍由 JJ 生成。把高峰留给国境和地标，优先在宽河谷、缓坡、海岸台地选首都、镇和路；不要全图裁平，也不把山顶强判成城市。
2. 在独立新世界从两座首都和三个小镇开始。首都优先连续可建陆地，水、洞口及悬崖排除；用航点寻路实走并确认道路没有跳沟或传送，成功才扩展到 16 阵营。
3. 用固定种子和固定区块范围记录原版 vs JJ 的生成耗时、内存峰值、路网可达，以及 NPC 跑线时的 tick 耗时。首次区块生成和区块已存在的结果分别统计。首次只生成小范围，不直接整图预生成。
4. 天堂入口回归必须单验：旧入口默认跟随主世界最大 Y，JJ 会把原版 y319 的入口推到 y2031；不能把新上限默认当作城镇到天堂的合理入口。先在 JJ 测试设置保留已知门高近 y319，并检查实际地形净空。保持正式门高/坠落返回不动，直到确认新世界的可靠选址和往返。

## Source QA command

Use `-PqaNationSurvey` when starting the independent JJ development source
client with `qa/source-client.init.gradle`. This disables the old spawn grid
only in the new survey test; it does not change the public default.
An operator can run `/nationplan 48` for a 97×97 chunk window. It samples
up to eight already loaded chunks per tick and does not force load unexplored
chunks; the graph solver receives an immutable snapshot. An incomplete survey
reports missing sites rather than painting or teleporting anything. Check the
suggested lines at block level before creating terrain, buildings or NPC jobs.
