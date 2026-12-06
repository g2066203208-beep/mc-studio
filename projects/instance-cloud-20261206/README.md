# 云端 Minecraft 完整实例快照｜2026-12-06

不是建筑用的最小包。原实例为 Minecraft Java 1.21.1、NeoForge 21.1.268、Java 21。实际进入世界的日志列出 63 个 Mod ID，包括平台、内嵌依赖和从源码启动的自制 `aeroprobe`；`mods/` 的 45 个外层 JAR 全部锁定文件名与 SHA-256。

| 文件 | 内容 |
|---|---|
| [mod-manifest.json](mod-manifest.json) | 全部 JAR 的名字、ID、版本、SHA-256、下载来源及依赖、实际加载来源 |
| [config-manifest.json](config-manifest.json) · [筛查说明](config-audit.md) | 经筛查的配置逐文件校验、资源包和光影配置、实际空目录 |
| [runtime.json](runtime.json) | 游戏、JVM、加载器、启动方式，以及自制源码归档的校验 |
| `config-overlay.zip` | 配置和客户端选项；没有玩家存档、账号或令牌 |
| `aeroprobe-source.zip` | 实际使用的自制 Gradle 源码，不把它当成第三方 Mod JAR |

## 安装

在 MC Studio 仓库根目录执行：

```bash
python3 projects/instance-cloud-20261206/tooling/install.py --audit
python3 projects/instance-cloud-20261206/tooling/install.py --destination /tmp/mc-studio-cloud-game
bash projects/instance-cloud-20261206/tooling/start-linux.sh /tmp/mc-studio-cloud-game
```

只接受锁定的 SHA-256；如果官方源无法获取同样字节，安装会明确报缺，不换版本、不留下半套环境。可加 `--seed /path/to/exact-jars-and-packs --offline` 复用自己已有的原文件（平铺）。安装不覆盖任何旧实例。没有私人存档，也不需要登录玩家账号；着色器缓存和女仆默认素材由原 Mod 再生。

## GitHub Actions

[Cloud Minecraft instance reproduction](../../.github/workflows/cloud-minecraft-instance.yml) 支持 `audit`（核对清单与配置）、`install`（从官方源安装并逐件核对哈希）、`launch`（安装后运行真正的 NeoForge 客户端，比较实际加载 ID/版本）。Actions 不上传原存档、私人日志或第三方 Mod JAR。

已验证：原实例进世界后的 63 个 Mod ID 都对上来源。使用本机原始文件在隔离目录重装 45 个 JAR 和 1 个光影包，全部哈希通过。完整远程下载与新实例客户端的验收请看对应运行，不能从原存档成功推断 GitHub Actions 已进游戏。
