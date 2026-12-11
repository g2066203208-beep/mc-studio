# NPC 源码保全核对

## 已核实：之前的 NeoForge NPC 工程确实在 GitHub

旧线 MC Studio / reme_studio：固定提交 `272fd6e3b62a23b144e422fa36e953b9cf089c2a`。该提交的 [Gradle 工程](https://github.com/g2066203208-beep/mc-studio/tree/272fd6e3b62a23b144e422fa36e953b9cf089c2a/mod)、[PlayerNpcEntity 源文件](https://github.com/g2066203208-beep/mc-studio/blob/272fd6e3b62a23b144e422fa36e953b9cf089c2a/mod/src/main/java/dev/reme/mcstudio/npc/PlayerNpcEntity.java)、NPC 注册、GameTest 及 Gradle wrapper 可访问。gradle.properties 为 MC 1.21.1、NeoForge 21.1.262、0.7.2-dev。源文件存在不等同此轮重新编译整个历史项目。

## 分开标注：当前 Real Walkers 并非同一个 modId 或源码树

当前测试底座为 realwalkers 0.11.27，实体代码命名空间 dev.realwalkers，NeoForge 21.1.268。云机留有相关 JAR、逐步测试归档，以及新增原创模块源文件；可核对共享属性、持久物品、箱子 API、动画以及其他扩展源码。正式测试底座 JAR SHA-256：`0bd341db19bfac6f7aedf6520cc521c525828c7c0d80c6b12221eac24ddae41c`。对目前可访问的项目工作区、关联 GitHub 分支和归档做定位后，还不能确定找到了这版 `dev.realwalkers.Walker`/`Walkers` 核心的原始全量 Java 工程及独立 Gradle 注册入口。不要把上一条的 PlayerNpcEntity 改名说成当前本体，也不要把反编译说成归档原源码。

## 记录要求
新改动保留 Lua/Java/Gradle 等实际源文件、注册与原创资源、依赖版本、独立构建命令、版本提交和测试结果。开发可复现之后才做正式发布；缺口显式标记。仅以确认有权公开的素材发版，第三方依赖提供版本与来源。既有可用正式包和存档不覆盖。
