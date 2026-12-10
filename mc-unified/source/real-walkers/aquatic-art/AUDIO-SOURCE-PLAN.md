# 18 件水族乐器 · 授权音源和低内存交付方案

**状态：音源出处/授权证据及加工验收方案已核；未下载源库，未从本表生成音频，未测音质、体积、占用或实机。** 范围是美术表的 18 件，不意味着现有 13 件运行时物品包已恢复另外 5 件。资源不从付费采样库、视频、游戏音轨或不明 SoundFont 拆取；不把相邻乐器或 MIDI 合成通用音色当真实录音。

## 18 项音源

| ID／乐器 | 直接可追溯来源与权利 | 裁剪重点 |
|---|---|---|
| `guitar` 木吉他 | FreePats [Nylon-String Acoustic Guitar](https://freepats.zenvoid.org/Guitar/acoustic-guitar.html)，真实西班牙古典吉他录音，CC0。此为**尼龙弦**；若美术定位必须是钢弦民谣琴，应换经授权的钢弦真录，不能把这份叫钢弦。 | 留拨弦瞬态及自然衰减，保留必要层；不抽别的吉他提高音符数量。 |
| `electric` 电吉他 | FreePats [Clean Electric Guitar](https://freepats.zenvoid.org/ElectricGuitar/clean-electric-guitar.html)，Fender 电吉他直录，CC0。 | 从干净声做自研轻失真/音箱滤波；不必为同一音高重复缓存全套效果版本。 |
| `bass` 电贝斯 | Andrea Biasior [Clean Electric Bass](https://freepats.zenvoid.org/ElectricBass/clean-electric-bass.html)，Yamaha RBX 电贝斯录音，CC0。 | 首波保留拨弦，弱音不能只把同一层调小；优先保存低音的自然尾音。 |
| `violin` 小提琴 | [爱荷华大学独奏小提琴](https://theremin.music.uiowa.edu/MIS-Pitches-2012/MISViolin2012.html)；[MIS 总站许可](https://theremin.music.uiowa.edu/mis.html)明示录音可下载并用于项目，不限用途。CC0 备选为 [VSCO 2 CE 作者仓库](https://github.com/sgossner/VSCO-2-CE)中的 solo violin。 | 弓拉和拨弦若分别支持就分别映射；默认独奏弓拉，弓发动和收尾不换成合奏弦乐。 |
| `cello` 大提琴 | [爱荷华大学独奏大提琴](https://theremin.music.uiowa.edu/MIS-Pitches-2012/MISCello2012.html)，Charles Quenoil 大提琴，由 Yoo-Jung Chang 演奏。适用同一 MIS 项目授权。 | 按弦归档优先抽取低区 C/G 及常用高区；别把 VSCO 的 cello section 标成独奏。 |
| `harp` 竖琴 | FreePats [Concert Harp](https://freepats.zenvoid.org/OrchestralStrings/harp.html)，样本来自 Versilian CC0 的 VCSL；FreePats 提供选配。 | 每根拨弦保留起音、共鸣/自然尾音；区分连拨与齐拨，不用吉他替。 |
| `flute` 横笛 | [爱荷华大学 Flute](https://theremin.music.uiowa.edu/MIS-Pitches-2012/MISFlute2012.html)；同一 MIS 项目授权。CC0 备选为 VSCO 2 CE 的 flute。 | 正常横吹气头，保持期以不颤音/轻颤音样本为候选；不改用中音长笛、竖笛或陶笛填充。 |
| `recorder` 竖笛 | Eugene Vlaskin [FreePats Recorder](https://freepats.zenvoid.org/Wind/recorder.html)，木制竖笛实录，CC0。 | 保留气道起音，别用横笛声代替；注册表只开放这套真实音域与验过的邻音。 |
| `trumpet` 小号 | [爱荷华大学降 B 小号](https://theremin.music.uiowa.edu/MIS-Pitches-2012/MISBbTrumpet2012.html)；同一 MIS 项目授权。VSCO 2 CE 的无弱音器小号可作 CC0 备选。 | 喷音与弱进音分开；音高用测得实音建表，不能再把文件名当谱面移调一次。 |
| `trombone` 长号 | [爱荷华大学次中音长号](https://theremin.music.uiowa.edu/MIS-Pitches-2012/MISTenorTrombone2012.html)；同一 MIS 项目授权。VSCO 2 CE 的 tenor trombone 可作 CC0 备选。 | 如未实装连续滑音，不宣称支持 glissando；滑管实际演奏部位由姿势合同另验。 |
| `horn` 圆号 | [爱荷华大学圆号](https://theremin.music.uiowa.edu/MIS-Pitches-2012/MISHorn2012.html)；同一 MIS 项目授权。VSCO 2 CE 的单圆号可作 CC0 备选，不用 Horn Section 冒充独奏。 | 保留圆号慢起及力度前后的音色差异，不只改音量。 |
| `saxophone` 中音萨克斯 | [爱荷华大学降 E 中音萨克斯](https://theremin.music.uiowa.edu/MIS-Pitches-2012/MISEbAltoSaxophone2012.html)，Michael Giles，逐音 AIFF，含带/不带颤音；同一 MIS 项目授权。 | 用实测音高排键区，先选 NoVib；不用高音/次中音萨克斯填充缺音。页面录制/转换声道记载和后缀不同，实际以 `ffprobe` 为准。 |
| `drums` 架子鼓 | Lars Muldjord 原录，[FreePats MuldjordKit 双声道版](https://freepats.zenvoid.org/Percussion/acoustic-drum-kit.html)，CC BY 4.0；[发布 README／署名要求](https://github.com/freepats/muldjordkit)。 | 真底鼓、军鼓、嗵、开合踩镲和各镲分开；每件 2 力度 × 2–3 个交替实录起步，不用整份 16 麦克风原包。踩镲/铜镲尾音是辨识重点。 |
| `handpan` 手碟 | [FreePats Hang tuned in D minor](https://freepats.zenvoid.org/ChromaticPercussion/hang.html)，2017 实录的 Hang，CC0。声库作者注明只有实物发出的音；不推荐普通变速填补缺失半音。 | 只允许 SFZ/实际录音明确的音位，导入不在音域的谱时请改编或提示，无音不偷换钟琴。只选少数力度和循环随机样本。 |
| `grand` 三角钢琴 | Alexander Holm [Salamander Grand Piano V3：真实 Yamaha C5](https://freepats.zenvoid.org/Piano/acoustic-grand-piano.html#Salamander_Grand_Piano)，CC BY 3.0；同页 YDP 是来自 Yamaha Disklavier 音源的另一个 CC BY 3.0 选项；**页面首先列的 Upright Piano KW 确实是立式琴，不能当三角琴**。 | 正常 2–3 力度、采样根音原则每小三度；分离琴槌/抬键/踏板音可轻量复用；砍长尾前测试低音延音。 |
| `piano` 随身贝壳电子琴／keytar | FreePats [Synthesized Piano FM-Piano1](https://freepats.zenvoid.org/ElectricPiano/synthesized-piano.html)，CC0 的原创 FM 电钢琴式采样。**是 FM 电声，不是 Yamaha DX7 硬件真录**；便携控制器/电子琴模型本身不规定音色。 | 选独立 FM patch 标明谱种，不用三角琴采样看图换名。可留一个自研缓慢合唱，不强行频谱磨亮。 |
| `sampler` 采样打击垫 | 设备没有统一“真录音色”。以 [FreePats Electric and Synthesizer Percussion](https://freepats.zenvoid.org/Percussion/electric-percussion.html) 的 CC0 电子打击作为合法具体种子，在此基础编 4×4 独立 pad：底鼓/军鼓/开闭镲、clap/tom/rim/shaker，其余以授权声或本项目原创短合成补齐；不要塞不明歌曲或人声样本。 | 16 格必须各有明文 ID 与来源，设计共享常用 PCM 的引用而不是复制磁盘文件。未找到的 pad 标空缺，未逐格听不算 16 格完工。 |
| `theremin` 特雷门琴 | **没有选入可确认授权的实录。** 工程首选项目原创连续电子特雷门合成（相位连续的基波与可控弱泛音、实时频率/音量映射）；不把半音离散萨克斯、正弦音符表或未经授权的视频抽声叫真录。若用户明确要求硬件实录，必须委约/取得明确分发权，再补这个缺项。 | 双手的音高/音量控制实现连续变化，音符切换保持相位，音高采用指数插值。提交用听测/诊断过的自有算法，不宣称某台特雷门琴的品牌还原。 |

### 授权落地

- 发布附件要有 `THIRD-PARTY-AUDIO-NOTICES.md`（发行包内 + 工程可见处）和逐轨素材清单：`instrumentId, rootMidi, velocity, articulation, alternate, author, assetURL, licenseURL, sourceVersionOrDate, sourceSha256, derivedSha256, changes`。写明裁剪、混单声道、重采样、均衡、层选择等修改。Steam/平台镜像不替代艺术家提供的源许可。合并别人的 SFZ 规则可能另有授权，要么证据确凿，要么按实际 WAV 自编映射；不把本项目许可错误覆盖第三方录音。
- CC0 起点：[Versilian 官方 CE 许可介绍](https://versilian-studios.com/vsco-community/)与[作者 VSCO-2-CE LICENSE](https://github.com/sgossner/VSCO-2-CE/blob/master/LICENSE)、[FreePats 许可说明](https://freepats.zenvoid.org/licenses.html)和每个产品页。VSCO 历史 README 同时有发行方的希望/署名请求，保留其应有署名和主页链接，解释是模组内派生音源，不出售原始库。优先固定版本/每文件 SHA，且核对特定子库没有额外条款。
- MuldjordKit：保留 Lars Muldjord、FreePats 处理者、源链接、[CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) 和修改说明，同时记录发行方指定字串 `Drum samples provided by DrumGizmo.org`。Salamander：Alexander Holm、URL、[CC BY 3.0](https://creativecommons.org/licenses/by/3.0/) 和修改说明，勿与鼓的 4.0 混用。MIS：致谢作者/演奏者与院系、原页和来源原有权限，不重新标成 CC0。具体来源/许可不能对应的文件阻止入包。

## 技术方案：压缩体积和运行内存分开

1. **离线主档保真。** 抽取必要的 note/velocity/articulation 源文件；存档在资源包以外（源 WAV/AIFF/FLAC，不进运行 JAR）。双声道版本供质量对比，空间音源优先经试听、检查相位后混单声道，用 16-bit 44.1 kHz 档作为质量基线；只有 A/B 无明显损失才把中低频层降至 32 kHz，把镲/铃等高频敏感音色保留 44.1 kHz。输出字段明确声道及采样率；只预分配所需缓冲。
2. **定好实际音高。** 先抽试听覆盖常用真实范围；保留原音做根音基准，用 FFT/YIN 验音，在鼻音/低音给足窗口。弦/管/键以每 2–3 半音一个真实根音、两层起步；只在验过的范围内做邻音变速（通常偏差不超过 ±2 半音）。鼓全部固定音色，手碟禁止转调补缺。以实音 MIDI 组织，移调乐器谱面可在另一个输入层转换，不能二次移调。保留力度映射和 round-robin 只是对同一演法取不同实录，不靠音量把鼓/弦伪造一整套力度。
3. **分三段发声，不循环吹气或首拨。** 风管/弓弦 = 一次原始起音（通常 70–260 ms，按音色测定）+ 同一根音稳定段（初选 250–800 ms；相位/过零一致处、20–50 ms 交叉淡入淡出）+ 音源自带收音或自然释音（初选 70–250 ms）。必须试听检查 loop 颤、点击、音色跳变和快速再起音；不得为了预算循环尾端加长假余音。钢琴、吉他、竖琴、鼓、手碟优先原始起音 + 自然衰减，长音尾在缓存预算下按需要流式消费，轻音符退场可以 3–10 ms 柔和释放；钢琴低音必要时使用稳定衰减段加释音乐音，不上来就把全部样本截成一秒。采样垫固定 one-shot；特雷门属于相位连续合成，无需磁盘音符库。
4. **输出为 Minecraft 1.21.1 使用的 Ogg Vorbis，不把 Opus/AAC 改后缀。** 每个 clip 建议一份单声道 Vorbis VBR（先 64–96 kb/s 试，镲、细弱管音优先更高质量）；不要把逐音声库一次性 preload。现有 1.21.1 客户端源码 `SoundBufferLibrary.getCompleteBuffer` 会解码整个声音、按资源路径缓存；`SoundBuffer.getAlBuffer` 把 PCM 交给 OpenAL，随后清 Java 侧 `data` 引用，**不能用 Java 堆图证明 PCM 已不占运行内存**。原版 `getStream` 可按流解码，但原版 LoopingAudioStream 的整文件循环不是定点 attack/loop/release；确实要实现后者就做分段时钟/自有声部控制并纳入验收，有限长度一次音只叫“预览发声”。只有已确认本地集成路径能安全管理 OpenAL 后才启用自有队列；解码/缓存不得阻塞渲染或服务器线程。
5. **小热缓存 + 有界声部。** 保持少量首击 attack 热缓存；后续段在播放或邻近预热，后台任务限定并发。先尝试每客户端 ≤32 个活跃声音、最多 3–4 个后台解码；优先保留最近琴、主旋律、最近击键，其后低音与远处/已衰减声部，软淡出丢弃旧音。限制宿主一帧大量发声，多个鱼人分身可按队伍分声部而非重复开相同资源。全部打包的人声、模型与音频相互不涉及存档权限。一个 44.1 kHz mono 16-bit clip 每秒 PCM = 88,200 字节，不是 OGG 大小；如果 32 声 × 3 块 × 2,048 帧 × 2 字节，则流式 PCM 队列约 0.375 MiB（另计解码器、Java/本地、OpenAL 管理和 FIFO。双驻留时双算）。256 个 0.25 秒 attack 总 PCM 约 5.38 MiB。设可逐出的 PCM 预算，不能在原版非逐出缓存里挂 18 套全音域后宣称“低内存”。

### 实测发布门槛（建议指标，非现成成绩）

| 项目 | 预算与证据 |
|---|---|
| 分发增量 | 完整 18 项轻量音包相对无音乐 JAR 增量目标 ≤ 28 MiB，分开报压缩资源体积和原录库体积；若某件真实录音只能在超目标时保持辨识，列为可选高品质资源包，别替成假音色以通过体积门。 |
| 常驻/峰值内存 | 同存档、同相机、关闭其他新音源。使用自有 PCM 计数器分 **Java/直接缓冲、估算 OpenAL PCM/流式队列**，加同一进程 RSS 统计。目标稳态音频增量 ≤ 16 MiB，切换 18 项与合奏峰值 ≤ 32 MiB。重复换乐器 10 轮、离场后观察 60 s 不持续上涨。后台解码有界，不能只展示平台/本地音频看不到的 Java heap。 |
| 动作/声音延时 | 冷缓存首次 < 150 ms、热缓存 > 95% ≤ 60 ms（要逐端用 tick/audio loopback 或 OBS 波形与手部时间戳测，不把网络条件隐去）；本地单人和多人各跑 1 份。没有音频实录则这些时间都不算过。 |
| 配器/帧率 | 用 18 件各自 6–12 秒独奏盲听比源样；随后在同一存档固定镜头录一组 8 声部、再录 18 角色限 32 音合奏 60 s。记录额外 CPU P95 目标 ≤ 1 ms/tick（分客户端与服务端），额外渲染 P95 目标 ≤ 1 ms，音频 underrun 计数 0，爆音 0；迅速换气、滑管连续滑音、钢琴低音尾、架子鼓镲响和手碟不填缺半音作为重点样例。 |
| 完整性 | 发布前脚本比对**实际装入项目**的 18 个 ID、音域、许可记录、至少两份样本/原创生成清单以及可用音色示范。若手碟、特雷门或真实钢弦偏好还没通过，写清未通过项；不把任何代理声音算成已完整交付。 |

不在此轮下载 157 MiB 的整鼓、707 MiB 的整钢琴或几 GiB 的 Versilian 仓库；按已核验源逐件选择或委托素材收集，源库可支持断点选取时优先只抓必需根音与力度。版权证据获确认，才可把 derivative 音频放入运行包。交付给用户的应该是**实测过的乐器音色、听辨短样和实际大小/内存表**，本文件只是可执行的选材/制作路径。
