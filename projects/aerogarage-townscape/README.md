# AeroGarage 方块小镇样板区｜2026-12-06

从真实 NeoForge 世界导出的**独立参考版本**：一栋两层四户老公寓、公共卫浴、院子和两家便利店。不是浏览器模拟世界，也不是整个玩家存档。保留原工程、原世界、原 CI。

- [同机位修改前后实拍](evidence/front-before-after.jpg)
- [方块快照和 SHA-256](snapshot.json) · [版本要求](install-mods.txt)
- [Actions 打包入口](../../.github/workflows/aerogarage-townscape.yml)

## 在原生 Minecraft 中放置

1. 使用 Java 21 / Minecraft 1.21.1 / NeoForge 21.1.268，按清单安装原模组。新建隔离测试世界，不要在原存档或正式服试放。
2. 下载 Actions 的产物，解开外层下载包。把里面的 `AeroGarage-Townscape-20261206-datapack.zip` 放进测试世界的 `datapacks/`。
3. 在主世界移动至测试区附近，以拥有命令权限的玩家执行 `/reload`。确认 **x16–47、y70–85、z0–15** 的目标区域空置；模板包含空气，会替换整个长方体。不要旋转或挪坐标，商店的归属初始化按原坐标执行。
4. 只执行一次：

   ```mcfunction
   /place template aerogarage:townscape_20261206 16 70 0
   /function aerogarage:bind_shop_owner
   ```

   后一条必须由实际测试商店的玩家执行；它设置两张桌布归属，并在两个指定座位补上缺少的店员，不改存量或已收款。导入后要复查店员、取单、收银、库存和取货，不能把导出前验证当作导入后验证。

## 已验证与未验证

- 原云端 Minecraft：改造后街面至两户、二楼双跑楼梯、西侧至后院实走通过；两间店曾各跑通一次实际收款、扣库存和取货。此版本保留原方块和库存 NBT，两位店员由安装函数创建。
- 仓库自动任务：校验快照、项目文件与打包结构。**不启动游戏**，也不改原有客户端工作流。独立测试世界重放及完整整合包兼容在实际通过后另行标记。
- 不包含玩家档案、世界全图、JAR、游戏登录状态、客户端日志和其他工程。
