# 《唯一神》十六色阵营与音乐总纲
V3 · 基础阵营融合音乐与隐藏阵营独立音乐 · 设计记录（非已上线功能清单）
 
## 最高创作原则：好听优先，主旋律第一

- 最高且不可妥协的目标：整首音乐本身非常好听，主旋律一出现就能抓住人、打动人，具有独立辨识度和反复聆听价值。
- 主旋律优先于复杂和声、演奏难度、配器数量、风格纯度和制作规模；任何技术都只能服务于听感。旋律不够好听直接淘汰，不以技术评分补偿。
- 即使只有一把吉他、一架钢琴或一件其他乐器，只要能表达阵营并打动玩家，就可以成为正式主题曲。配器表、速度、段落和融合风格均是创作起点而非硬性限制。
- 第一乐句即给出值得记忆的旋律或鲜明动机；不强制所有作品采用相同开场、AABA、独奏、高潮或收尾模式。
- 全曲每一段都应好听且具有自然的情绪发展，不能只靠一个高潮或副歌；不要无意义的炫技、冗长铺垫、机械循环、杂乱和声或堆叠乐器。
- 各派拥有不同音乐人格与独立主旋律；学习《荒野之息》等作品的主题记忆点与世界观契合，而非模仿旋律、固定日式风格或全派统一曲式。
- Suno提示词先写旋律的情感、轮廓与记忆点，再写最必要的风格和配器；避免过度指令冲淡旋律。允许模型自然结束，不强行截断。
- 自动音频分析仅验证技术特征、结构和结束状态，不代表用户听感验收。最终选曲以用户实际试听为准；未获认可保留候选身份，不自动重生成或消耗额外积分。

## 阵营约束
16 个颜色席位、15 个有玩法方向；淡灰正式保留，星墨画庭为候选而非定案。玩家开局为流浪者，不占第17色；走公共道路不自动换阵营。阵营按长期生活方式与玩法区分，不按物种分组。村民可在各派存在，猎人为职业，狼人、吸血鬼、星墨灵为种族或进阶路线；候选画师派若获批准才占淡灰。阵营、种族、职业分轴。旧代码 ConcreteTerritories 的 starter=light_blue、wayfarer=orange 只作颜色映射；本次不重命名注册ID或修改存档、领地、技能。
 
## 01 天堂派（white / white）
状态：active_direction
 
玩法：回应祈祷和救援；独立天堂，无血量、饥饿、温度压力与死亡惩罚，但非创造模式。救单人→护送村落撤离→查明灾病根源→帮助重建并自主存续；滥用神力受惩。
 
音乐：Gospel × Soul × Sacred Classical；68–85 BPM；12/8。

现有乐器映射：三角钢琴 `aquaticorchestra:grand`、横笛 `aquaticorchestra:flute`、大提琴 `aquaticorchestra:cello`、小号 `aquaticorchestra:trumpet`、架子鼓 `aquaticdrums`。

录音目标配器：concert grand、pipe organ、gospel choir、cello、trumpet、drums。

主奏（现有映射）：三角钢琴。慈悲、救赎与信仰；福音呼应、丰富和声、神圣感人的高潮。

文化冲突（提案）：拒绝下界的暴烈和亡灵对死亡的崇敬。

制作备注：合唱和管风琴是录音方向，非已实装乐器；世界观音乐与可演奏乐器分开。

## 02 海洋派（blue / blue）
状态：active_direction
 
玩法：鱼人学习乐器、作曲与实时演奏；实际音符和节奏、曲式可对应治疗、鼓舞、扰乱、风雨和引雷。自由演奏不误触技能；中期分声部支援船队探索遗迹，后期借海域与多人合奏发动海啸。乐器施法是核心，不是点按法杖。
 
音乐：Cool Jazz × Modal Jazz × Bossa Nova × Jazz Waltz × Jazz Fusion × Latin Jazz；100–144 BPM；Swing / Bossa / 3/4爵士圆舞曲。

现有乐器映射：三角钢琴 `aquaticorchestra:grand`、中音萨克斯 `aquaticorchestra:saxophone`、电贝斯 `aquaticorchestra:bass`、架子鼓 `aquaticdrums`、民谣吉他 `aquaticorchestra:guitar`。

录音目标配器：concert grand、saxophone、electric bass、jazz drums、classical guitar。

主奏（现有映射）：三角钢琴。自由、浪漫、深邃；即兴、调式与高级和声。

文化冲突（提案）：拒绝机械工业的固定节奏束缚和虫族绝对同步。

制作备注：古典吉他是录音目标，现有guitar仅作映射。

首曲《深蓝的自由》两首候选已生成，尚待用户选择；[完整提示词、曲目与自动听感检查](one-god-ocean-theme.json)。

## 03 机械工业派（orange / wayfarer）
状态：active_direction
 
玩法：动力、传动、加工→矿料产线、列车装卸→实际航空载具运货；地面制造、铁路、飞艇为同一生产物流体系。断动力、材料或航线要真实修复。
 
音乐：Funk × Industrial Electro × Jazz-Rock；108–125 BPM；4/4 sixteenth-note syncopation。

现有乐器映射：电贝斯 `aquaticorchestra:bass`、电吉他 `aquaticorchestra:electric`、电子琴 `aquaticorchestra:piano`、采样器 `aquaticorchestra:sampler`、架子鼓 `aquaticdrums`。

录音目标配器：electric bass、electric guitar、electric keys、sampler、drums。

主奏（现有映射）：电贝斯。精准、效率、生产力；机械咬合、强劲贝斯。

文化冲突（提案）：鄙视自然派的不规则与奥术派的不可预测。

制作备注：工业合成器及机械音色需验收。

首曲《世界的引擎》采用70s Funk × Jazz-Funk × 80s Boogie，旋律优先；两首候选已生成，待用户试听选择。[完整提示词与听感记录](one-god-industry-theme.json)。工业电子保留为辅助变奏。

## 04 奥术派（cyan / cyan）
状态：active_direction
 
玩法：研究卷轴与材料，准备法术；控场、护盾、净化、仪式；多人维持结界或解除诅咒。受准备、消耗、施法条件约束。参考 Iron’s Spells ’n Spellbooks。
 
音乐：Baroque × Neoclassical；84–116 BPM；contrapuntal meter。

现有乐器映射：竖琴 `aquaticorchestra:harp`、竖笛 `aquaticorchestra:recorder`、小提琴 `aquaticorchestra:violin`、大提琴 `aquaticorchestra:cello`。

录音目标配器：harpsichord、harp、violin、cello、recorder。

主奏（现有映射）：小提琴。理性、秩序、神秘；赋格与卡农。

文化冲突（提案）：排斥机械音乐的重复与自由爵士的即兴。

制作备注：羽管键琴为目标音色，未确认实装。

## 05 村镇自治派（yellow / yellow）
状态：active_direction
 
玩法：食物、住处、仓地→NPC真实工作、存取、交易、运输→多个聚落的商道、分工、防卫及物资调度。参考 MineColonies；黄色专长治理，非垄断村民。
 
音乐：City Pop × AOR × Soft Rock；96–116 BPM；4/4。

现有乐器映射：电子琴 `aquaticorchestra:piano`、电贝斯 `aquaticorchestra:bass`、电吉他 `aquaticorchestra:electric`、中音萨克斯 `aquaticorchestra:saxophone`、架子鼓 `aquaticdrums`。

录音目标配器：electric keys、electric guitar、electric bass、saxophone、drums。

主奏（现有映射）：电子琴。繁荣、商业、街道与都市生活；温暖怀旧的流行旋律。

文化冲突（提案）：拒绝灾厄派的掠夺和自然派的无组织状态。

制作备注：日式都市流行仅在本派为明确核心审美，不扩散至其他派。

村民主唱：用户提出新增声乐方向；以原创新歌导唱经授权 RVC 转换成村民音色，详见 [技术研究](VILLAGER-VOCAL-RESEARCH.md)。目前未转换或实装。

## 06 雇佣兵派（gray / gray）
状态：active_direction
 
玩法：独行委托报酬和装备→招募专长成员、薪酬、信誉、据点→大型护送、追捕、冲突委托或地下势力。以契约、信誉、人手扩张为核心，枪械是工具。
 
音乐：Electric Blues × Blues Rock × Trip-Hop；76–108 BPM；shuffle / broken beats。

现有乐器映射：电吉他 `aquaticorchestra:electric`、三角钢琴 `aquaticorchestra:grand`、中音萨克斯 `aquaticorchestra:saxophone`、电贝斯 `aquaticorchestra:bass`、架子鼓 `aquaticdrums`。

录音目标配器：electric guitar、piano、saxophone、electric bass、drums。

主奏（现有映射）：电吉他。沧桑、契约、利益、地下酒馆；粗粝吉他与冷漠夜间律动。

文化冲突（提案）：嘲讽天堂理想主义与其他派宏大信仰。

制作备注：Trip-Hop为夜间/潜行辅助变奏，蓝调为主。

## 07 灾厄强盗派（light_blue / starter）
状态：active_direction
 
玩法：灾厄前哨起家，主动争夺商道与村镇物资，战利品回营地，寨群互相补给并面对村镇联合反制。参考 Illager Invasion；不同于接受委托的佣兵。
 
音乐：Folk Punk × Balkan Brass；145–180 BPM；fast duple / odd meters。

现有乐器映射：民谣吉他 `aquaticorchestra:guitar`、小提琴 `aquaticorchestra:violin`、小号 `aquaticorchestra:trumpet`、长号 `aquaticorchestra:trombone`、架子鼓 `aquaticdrums`。

录音目标配器：acoustic guitar、violin、trumpet、trombone、drums。

主奏（现有映射）：民谣吉他。叛逆、掠夺、狂放；急促扫弦与粗犷铜管。

文化冲突（提案）：拒绝黄色文明秩序与灰色契约束缚。

制作备注：奇数拍为可选变奏。

## 08 龙族（pink / pink）
状态：active_direction
 
玩法：玩家自己化龙；幼龙小巢→身体成长、地形起降、吐息、觅食探索护巢→经营巢域，成熟飞行和龙息守护及护送。参考 Dragon Survival；不等于末地派、末影龙Boss或驯龙。
 
音乐：Chinese Guofeng × Chinese Classical Instrumental × Chinese Chamber Music；76–108 BPM；free introduction / measured pulse。

现有乐器映射：横笛 `aquaticorchestra:flute`、竖琴 `aquaticorchestra:harp`、小提琴 `aquaticorchestra:violin`、大提琴 `aquaticorchestra:cello`、架子鼓 `aquaticdrums`。

录音目标配器：guzheng、dizi、erhu、xiao、pipa、chinese_dagu。

主奏（现有映射）：横笛。山河、云海、传承、东方龙威严；五声调式、气韵与留白。

文化冲突（提案）：强调血统传承、山河与自然气韵，与工业放克、下界金属、虫族迪斯科形成反差。

制作备注：中国民族乐器为用户明确指定的录音方向；真实笛子、古筝、二胡、箫、琵琶、中国大鼓未确认实装。

## 09 虫族（magenta / magenta）
状态：active_direction
 
玩法：蜜蜂支系授粉育幼扩巢；蜘蛛支系织网攀爬感知护巢。食物巢室→巢室信号分工→采集点、育幼室、巢心网络。蜂群可与邻居互利，蜜蜂不另占色。
 
音乐：Disco × French House × Hi-NRG；118–136 BPM；4/4 four-on-the-floor。

现有乐器映射：电贝斯 `aquaticorchestra:bass`、电子琴 `aquaticorchestra:piano`、电吉他 `aquaticorchestra:electric`、采样器 `aquaticorchestra:sampler`、架子鼓 `aquaticdrums`。

录音目标配器：electric bass、electric keys、electric guitar、sampler、drums。

主奏（现有映射）：电贝斯。蜂巢、同步、集体意识；持续律动、循环动机与整齐协作。

文化冲突（提案）：排斥海洋派个人即兴和绿色自由散漫。

制作备注：法式浩室和Hi-NRG是配套变奏。

## 10 亡灵派（brown / brown）
状态：active_direction
 
玩法：感染后继续故事；僵尸→骷髅→灵体→梦魇→摆渡人→死神，依次换玩法（尸群、穿行、暗手、灯笼引魂、送行）。尸潮属亡灵，幽界不复制进阶。
 
音乐：Gothic Requiem × Dark Classical；45–70 BPM；slow triple / rubato。

现有乐器映射：大提琴 `aquaticorchestra:cello`、圆号 `aquaticorchestra:horn`、三角钢琴 `aquaticorchestra:grand`、特雷门琴 `aquaticorchestra:theremin`。

录音目标配器：pipe organ、cello、French horn、piano、low choir。

主奏（现有映射）：大提琴。死亡、灵魂、永恒；肃穆的送别，不等同邪恶。

文化冲突（提案）：拒绝天堂将死亡视为必须克服的命运。

制作备注：管风琴与低声部合唱为录音目标，非已实装。

## 11 异变生灵（暂名）（lime / lime）
状态：active_direction_name_provisional
 
玩法：狼人嗅迹、四足运动、协作；吸血鬼夜行、蝠形或血雾并规划日间安全。中后期血统关系、领地与庇护所，不强设统一王国军。猎人为职业，苦力怕等野生生灵归绿色。
 
音乐：Dark R&B × Neo-Soul × Dark Tango；72–96 BPM；half-time / tango branch。

现有乐器映射：电子琴 `aquaticorchestra:piano`、电贝斯 `aquaticorchestra:bass`、大提琴 `aquaticorchestra:cello`、电吉他 `aquaticorchestra:electric`、架子鼓 `aquaticdrums`。

录音目标配器：electric piano、electric bass、cello、electric guitar、drums。

主奏（现有映射）：电子琴。欲望、夜色、野性、优雅；高级和声、松弛切分。

文化冲突（提案）：反感天堂对异变的规训和虫族的整齐同步。

制作备注：探戈用于吸血鬼支系，主风格为R&B。

## 12 自然混沌派（green / green）
状态：active_direction
 
玩法：没有国王或统一军团；野生生灵依环境习性生存，独行打猎、迁徙、避敌、短时合作，非同一统治。终局适应生态而非森林帝国；暮色森林仅探索地区。
 
音乐：Celtic Folk × Nordic Folk × Psychedelic Folk；自由速度；free / irregular meters。

现有乐器映射：横笛 `aquaticorchestra:flute`、竖笛 `aquaticorchestra:recorder`、竖琴 `aquaticorchestra:harp`、民谣吉他 `aquaticorchestra:guitar`、手碟 `aquaticorchestra:handpan`。

录音目标配器：wooden flute、harp、acoustic guitar、handpan、traditional percussion。

主奏（现有映射）：横笛。荒野、迁徙、原始生命；自然呼吸般节奏。

文化冲突（提案）：拒绝工业机械化及虫族集体同步。

制作备注：木笛及传统打击乐真实音色待验证。

## 13 下界派（red / red）
状态：active_direction
 
玩法：耐热装备、交换、安全锚点→猪灵贸易与跨熔岩运输→堡垒通道、凋灵仪式及高风险补给线。原版下界核心，扩展仅地貌内容参考。
 
音乐：Thrash Metal × Groove Metal；145–190 BPM；4/4 heavy syncopation。

现有乐器映射：电吉他 `aquaticorchestra:electric`、电贝斯 `aquaticorchestra:bass`、长号 `aquaticorchestra:trombone`、架子鼓 `aquaticdrums`。

录音目标配器：distorted electric guitar、electric bass、double-kick drums、trombone。

主奏（现有映射）：电吉他。熔岩、堡垒、战争与坚韧；强劲riff、低频冲击。

文化冲突（提案）：厌恶天堂柔和祷告。

制作备注：失真吉他和双踩鼓需音色及演奏验收。

## 14 末地派（purple / purple）
状态：active_direction
 
玩法：安全落脚、珍珠移动或滑翔→末地城勘察、回程锚点和补给岛→队友可重复走通的浮岛航线与遗迹回收。参考 Stellarity；与粉红化龙线不同。
 
音乐：Space Ambient × Berlin School；60–90 BPM；floating pulse / sequencer。

现有乐器映射：特雷门琴 `aquaticorchestra:theremin`、电子琴 `aquaticorchestra:piano`、竖琴 `aquaticorchestra:harp`、采样器 `aquaticorchestra:sampler`。

录音目标配器：theremin、analog synthesizer、electric keys、harp。

主奏（现有映射）：特雷门琴。虚空、星际、失重；演化音色与辽阔电子音序。

文化冲突（提案）：拒绝地面文明密集沉重的音乐。

制作备注：模拟合成器、音序器与空间效果待验收。

## 15 幽界派（black / black）
状态：active_direction
 
玩法：通过声音、震动、黑暗辨路，学习何时停；探索古城护送队友，建立可重复无声路线，接回队伍与遗物。参考 Deeper and Darker；不等于邪恶或尸潮，区别于下界补给耐热。
 
音乐：Musique Concrète × Electroacoustic × Dark Ambient；自由速度；unmetered。

现有乐器映射：采样器 `aquaticorchestra:sampler`、大提琴 `aquaticorchestra:cello`、特雷门琴 `aquaticorchestra:theremin`。

录音目标配器：sampler、low cello、theremin、environmental sounds。

主奏（现有映射）：采样器。黑暗、震动、感知、沉默；环境声音本身是作曲素材。

文化冲突（提案）：拒绝几乎所有高声量有规律的节奏文明。

制作备注：环境采样需合法素材及独立验收。

## 16 星墨画庭（候选）（light_gray / light_gray）
状态：reserved_with_candidate
 
玩法：正式淡灰预留席：无专属NPC、终局或主模组。候选画师派以星墨灵为核心：一阶双面纸人沿墙棱移动；二阶左调色板右画笔，方块/实体画板作画；三阶空中笔画实体交互；四阶画世界并无缝进入；五阶画境铺进现实（领域展开）；六阶连真实可见星星画星座。以亲手作画改变空间，与青色咒语施法区分。未批准前星墨灵保持独立种族线。
 
音乐：Impressionism × Chamber Art Pop；自由速度；rubato / elastic triple。

现有乐器映射：三角钢琴 `aquaticorchestra:grand`、竖琴 `aquaticorchestra:harp`、小提琴 `aquaticorchestra:violin`、横笛 `aquaticorchestra:flute`、手碟 `aquaticorchestra:handpan`。

录音目标配器：piano、harp、violin、flute、handpan。

主奏（现有映射）：三角钢琴。色彩、想象、创造；和声如颜料，旋律如笔触。

文化冲突（提案）：拒绝奥术派绝对公式，与机械放克、虫族稳定四拍和末地冷寂氛围形成反差。

制作备注：淡灰仍为预留席，星墨画庭为候选；Kawaii Future Bass移至隐藏网络神候选。

## 统一音乐制作规则
- 总主题：用户已选定《万物归一》昼夜两版，详见 [总主题曲归档](ONE-GOD-MAIN-THEME.md)。目标为钢琴主导的七重奏室内乐爵士与抒情芭乐，实际音色以成品为准；表达十六阵营纷争后从独占到共存的觉醒。
- 总主题选曲已由用户确认；尚未实际转录共同动机。冲突期各派应有独立主旋律，不强行融合或共享旋律；最终和解阶段才尝试不同主题的对位融合。
- 每派音乐需要独立主题、环境循环、战斗/危机变奏、归来/解脱变奏；共享动机不替代阵营独立旋律。世界音乐不等于技能施法：海洋派玩家自由演奏与施法判定隔离。
- 按现有18类乐器设计：aquaticorchestra 17件物品以及 aquaticdrums 独立架子鼓。圣乐合唱/额外管弦乐、电子音色等若后续需要扩充应独立审批，不宣称已有。现有钢琴、弦乐、鼓等原音源未在本轮重新提取或逐件试听。
- 先做60–90秒主题样稿验收主旋律与配器，正式版再扩展，分轨输出 MIDI、WAV、OGG 与循环点。技术检测不得代替真实听感验收。禁止机械齐按所有和弦、随机不协和音、持续全乐器同奏、无动机的音阶堆叠。自然错位触键、分解和弦、力度、踏板、连奏和必要留白；爵士终止可开放，但曲式必须完整。
- 音乐风格、速度、曲名、配器均为当前制作方向，不代表已经制作音频或实现运行时功能。

## V2 世界观与音乐冲突
- 各阵营采用独立主旋律，不以总主题换乐器代替。
- 冲突期不强行融合阵营音乐；边境可通过自然分句交替和安静过渡突出分裂。
- 最终和解时才尝试让不同独立主题形成可听的对位与共同和声；须实际作曲与验收。
- 阵营态度是设计提案，不自动引入玩家演奏禁令、敌对AI或游戏规则。
- 保留已选定的昼夜总主题原曲，不自动重新生成或覆盖；总主题今后若重制应减少欢乐与日式配乐倾向。
- 天堂此前两首四重奏生成为未批准候选，新福音方向不覆盖音频，亦不自动消费积分。

## 天堂派旧方向候选留档
- A：[A Prayer for All Souls](https://suno.com/song/272b67d1-fb4a-483d-96f4-dbc1b9a97746)，269.6秒，未批准；自动听感分析偏交响电影配乐，非严格四重奏。
- B：[A Prayer for All Souls](https://suno.com/song/48877a5c-cce1-4bc9-8f65-abd6008060d4)，269.96秒，未批准；自动听感分析偏交响电影配乐，非严格四重奏。

## V3 融合原则与隐藏阵营候选
- 每个基础阵营建立一个主风格与若干辅助风格；辅助风格服务于日常、战争、危机等变奏，不稀释主旋律辨识度。
- 隐藏阵营另设音乐目录，不占16色；网络神候选保留独立Kawaii Future Bass电子语言。
- 录音目标配器与现有Mod乐器映射分开；合唱、民族乐器、合成器等未确认实装。

### 网络神（未来隐藏阵营候选）
Kawaii Future Bass × UK Garage × Glitch Pop × Chiptune；140–165 BPM，半拍与碎拍。目标录音配器：明亮合成器、电钢琴、数字低音、电子鼓机、芯片音色、颗粒化采样。参考虚拟世界电子音乐语言，不复制现有曲目。独立于基础十六色，尚未定义颜色、正式ID、解锁或玩法，不宣称实装。
