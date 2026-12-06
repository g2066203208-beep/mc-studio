# 实际启动实例的模组与校验

- 目标目录：云端 Minecraft 1.21.1 / NeoForge 21.1.268 实例的 `mods/`，不是此前的网页替身或打包测试副本。
- 逐文件扫描 **45 个顶层 JAR**，其中 MezzConfig 独立分发的外层 JAR 只是容器，真实 Mod ID 来自其内嵌版本。JAR 内另外发现 **41 个递归归档条目**（包含多个外层 JAR 各自内嵌的副本，及仅供运行的 Java 库，并非 41 个独立下载）。
- 原实例以 AeroGarage 启动并实际加入单人世界。启动日志的 NeoForge 列表有 **63 个不同 Mod ID**；两个是框架提供的 Minecraft/NeoForge，一个是 Gradle 源集加载的自制 `aeroprobe` 0.0.1，其余均能对应到顶层或内嵌 JAR。已保留每个内嵌版本的提供路径；同一个 Mod ID 有多个候选时，以 `runtime_mods[].version` 为本次实际记录。
- 顶层 **43** 个 JAR 在 Modrinth 以 SHA-1 和 SHA-512 同时匹配发布文件；每项另记实际文件的 **SHA-256**。下列 **2** 项由原安装时留下的官方 CDN 下载来源与 SHA-512 核对通过；此次从云机重新连接 CDN 超时，仍须验证 GitHub Actions 下载是否可达。安装必须复核 SHA-256；不可用时只接受与清单 SHA-256 相同的原件。没有把存档、账号资料或依赖 JAR 放进 Git。
  - [Let it Walk! 1.0.0](https://www.curseforge.com/minecraft/mc-mods/let-it-walk/files/9867986)
  - [Sable Life 0.1.450](https://www.curseforge.com/minecraft/mc-mods/sable-life/files/9716156)

## 清单字段

- `jars[].mods[].dependencies`：取自对应 JAR 的 NeoForge/Fabric 元数据，包括依赖 Mod ID、类型、版本范围、顺序、客户端/服务端限制（发布者声明哪些字段便保留哪些）。
- `jars[].embedded_jars`：逐层列出内嵌文件、校验值、可能的 Mod 元数据与 JarJar 标识。内嵌库随外层 JAR 安装，不应再下载一份。
- `runtime_mods`：解析 `level1-front-layout.log` 中 NeoForge 实际发现的条目，并要求日志能同时证明目标世界确实启动并加入。没有上传原始游戏日志。
- `download.status=verified` 表示 Modrinth 发布目录中的 SHA-1/SHA-512 同时一致，或依据原官方 CDN 下载凭据复核 SHA-512 一致；安装仍须复核本清单的 SHA-256。`unverified` 表示没有验证可自动获得相同字节，绝不自动换成最新版或同名文件。
