# Aquatic Orchestra: 验收只从源码运行

Java 21、Gradle 9.2.1、NeoForge 21.1.268。源码入口不装、不解包、不修改旧 Aquatic Orchestra JAR；工程的分发归档任务关闭。

- `gradle clean check` 只编译和跑检查，不启动游戏。
- `gradle -PorchestraAudioResources=/path/to/local-audio -PqaWorld=OrchestraQA runClient` 直接运行编译目录。只在隔离 QA 游戏目录 `live-qa` 放现有演示世界的副本；不放旧 Orchestra JAR，不要并开 Minecraft。所有素材按原授权，音频、存档和验收原片不进入代码库。
- `local-audio` 下提供 `assets/aquaticorchestra/sounds.json` 和音频文件，不要把模组模型资源重复复制进去。可在已有合法的本地音频副本上执行 `python3 stage_horn_notes.py /path/to/iowa-horn-full /path/to/local-audio`，用逐音 SHA-256 的清单和原压缩档生成 44 条强吹直音的本地试听素材，不改公开资源。
- 2026-12-11 ModDevGradle `clean check` 和独立 javac 编译均通过，共 49 个主要 Java 文件及 21 个检查源文件。圆号输入门控、4 小节 10 个音和休止、错误阀位及长按不通关三项通过；从本地音源重新转出 44 条、均可解码。之前三音手动实机不当成这版完整跟谱。此次不与无缝天堂争抢游戏实例。
- 实机完整验收：逐个按 10 个谱音吹响，记录阀位、音高、持续、两次休止和最终成绩；录游戏原声音轨，并另跑错阀与长按不应通关的对照。

自动检查实录日志：用 `gradle -PhornTrace -PorchestraAudioResources=/path/to/local-audio -PorchestraQaRunDir=/path/to/horn-qa -PqaWorld=OrchestraHornPracticeQA runClient` 启动客户端，依次完成基准十音、
首音故意按错阀、整段持续按住左键三局。每局等十条判定完再退出乐器，录制独立游戏声轨。
`python3 tests/verify_horn_live.py <这一趟专用的客户端日志>` 检查十音顺序、累计分数、对照被拒、
起音和停音成对。脚本通过只证明客户端实际音频请求和评分，还需听验/测量游戏音轨，不能当作乐器已验收。

同时保留未后配的游戏音轨。在录音上记录每个有效音和两处休止的内部时间段，CSV 表头为
`cue,from_s,to_s`，cue 为 MIDI 或 `rest`。运行
`python3 tests/verify_horn_audio.py game.wav horn-windows.csv`（FFmpeg、NumPy）。这与客户端日志检查分开；
测的是音高和相对静音，不代替整段录像，时间段不要包含还在衰减的起止边缘或背景音乐。
## 圆号采样长度预检（16:37）
逐条解码 44 个本地实录至 8 kHz 单声道，按 50 ms 窗口核对每条音的有效段。
文件长度 2.198–3.033 秒；阈值取固定 RMS 0.005 与各音最大窗 RMS 的 7.5% 较高者。
这组练习里的 MIDI 53/55/57/59/60 到最后有效窗口至少 2.35 秒，足够覆盖最长 1.50 秒的谱音。
这只排除了样本过短的风险，不证明实际客户端松键、起音延时或超过样本长度的自由长吹已验收。

夹具准备：`python3 qa/prepare_horn_fixture.py <已有演示存档> <新的实机目录>`。确认唯一测试锁空闲
且没有航空学已排任务之后，用 `-PorchestraQaRunDir=<新的实机目录> -PqaWorld=OrchestraHornPracticeQA`
启动源码客户端；这个副本不导入正式测试场设置、旧模组 JAR 或世界锁文件。
