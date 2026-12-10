# 唯一 NeoForge 云端开发实例
- Minecraft 1.21.1 / NeoForge 21.1.268 / Java 21。
- 唯一游戏目录 `instance/`；启动 `bin/start.sh`（互斥锁阻止第二进程），可用 `--quickPlaySingleplayer HaloQA` 或 `AeronauticsDev`。两个既有世界保存在同一实例，不是两个客户端。
- `instance/mods`：Create 航空学、Sable、Real Walkers、镜头联动和所需依赖；`instance/resourcepacks`、`shaderpacks`：动画材质与光影；`source`：自研代码及恢复代码。
- `runtime` 是启动依赖，不是第二游戏实例。GitHub 公开分支 open-source/npc-camera-20261210 保存自研代码；每次更新先同步源码、资源和构建记录再发布。
- 原目录在验收前不删除。
