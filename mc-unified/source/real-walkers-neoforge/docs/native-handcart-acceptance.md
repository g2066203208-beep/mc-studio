# Godone 拉车验收与恢复

Minecraft 1.21.1 NeoForge，AstikorCarts Redux 1.2.4。保留原生手拉车和马拉小货车，没有替换原模组的车轮、牵引或碰撞。

- 玩家拉手车：输入前进键，朝正面迈步，车在身后，约 40.5 格。下面的重录版取代原影片的玩家段。
- 单马拉小货车：原生 supply cart，约 39.5 格，同一个 001–002 弯道。原影片的马拉段仍有效。

## NPC 接入

AstikorCarts Redux 的手车默认仅允许玩家。安装原模组后，在它的配置 `astikorcartsredux-common.toml` 中只改手车这一项，保留玩家、增加 Godone Walker：

```toml
[carts.hand_cart]
pull_animals = ["minecraft:player", "realwalkers:walker"]
```

Godone 的 `FactionRoadHandcart.assign` 可为步行 Walker 和其身后的空闲原生手车分配一条已铺装路线。未装 Redux 时不会加载第三方类。路障、掉钩、卸载会停止任务，不拖车穿越障碍物。本次不改马车和货车的牵引名单。

## 已验收的实机录像

原 MP4 存在云端 Godone 文档和聊天附件，不重新上传二进制到源码分支。

```text
5d90277e3d41121b29d59a2a0ff97ca85256cfcb73df31ebd8e54c298644819a  Godone-玩家正面拉小车-重录.mp4
ccd7a2daa5f84b5be12cc4303ab6f534ef90a6c47d72ed6957a67faeb106ef2b  Godone-玩家拉手车和马拉小货车-实机.mp4
```

## NPC 手车实机

2026-12-16 20:12（北京时间），在同一个超平坦存档的 001–002 弯道，已披挂的 Godone Walker 使用皮肤库的皮肤，沿路牵引原装手车 40.86 格并到达。由 NPC 自己寻路迈步，测试玩家只在旁观察。NPC 接受出发任务后无需每帧传送。未覆盖城市间长程卸载后自动续航。
