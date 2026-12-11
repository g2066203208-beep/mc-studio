# 《唯一神》十六色阵营与音乐总纲
2026-12-11 · 设计记录（非已上线功能清单）
 
## 阵营约束
16 个颜色席位、15 个有玩法方向；淡灰正式保留，星墨画庭为候选而非定案。玩家开局为流浪者，不占第17色；走公共道路不自动换阵营。阵营按长期生活方式与玩法区分，不按物种分组。村民可在各派存在，猎人为职业，狼人、吸血鬼、星墨灵为种族或进阶路线；候选画师派若获批准才占淡灰。阵营、种族、职业分轴。旧代码 ConcreteTerritories 的 starter=light_blue、wayfarer=orange 只作颜色映射；本次不重命名注册ID或修改存档、领地、技能。
 
## 01 天堂派（white / white）
状态：active_direction
 
玩法：回应祈祷和救援；独立天堂，无血量、饥饿、温度压力与死亡惩罚，但非创造模式。救单人→护送村落撤离→查明灾病根源→帮助重建并自主存续；滥用神力受惩。
 
音乐：浪漫主义古典 × 圣乐；72–84 BPM（制作起点而非硬限制）。
 
核心配器：三角钢琴 `aquaticorchestra:grand`、竖琴 `aquaticorchestra:harp`、横笛 `aquaticorchestra:flute`、大提琴 `aquaticorchestra:cello`。
 
主奏：三角钢琴。慈悲、神圣、温暖；钢琴独奏渐次扩展，如回应远方祈祷。

## 02 海洋派（blue / blue）
状态：active_direction
 
玩法：鱼人学习乐器、作曲与实时演奏；实际音符和节奏、曲式可对应治疗、鼓舞、扰乱、风雨和引雷。自由演奏不误触技能；中期分声部支援船队探索遗迹，后期借海域与多人合奏发动海啸。乐器施法是核心，不是点按法杖。
 
音乐：现代爵士 × Bossa Nova × Fusion；100–140 BPM（制作起点而非硬限制）。
 
核心配器：三角钢琴 `aquaticorchestra:grand`、中音萨克斯 `aquaticorchestra:saxophone`、电贝斯 `aquaticorchestra:bass`、架子鼓 `aquaticdrums`。
 
主奏：三角钢琴。自由、浪漫、灵动；即兴、切分与乐手对话。

## 03 机械工业派（orange / wayfarer）
状态：active_direction
 
玩法：动力、传动、加工→矿料产线、列车装卸→实际航空载具运货；地面制造、铁路、飞艇为同一生产物流体系。断动力、材料或航线要真实修复。
 
音乐：工业放克 × 电子爵士；120–138 BPM（制作起点而非硬限制）。
 
核心配器：电吉他 `aquaticorchestra:electric`、电贝斯 `aquaticorchestra:bass`、随身贝壳电子琴 `aquaticorchestra:piano`、采样打击垫 `aquaticorchestra:sampler`、架子鼓 `aquaticdrums`。
 
主奏：电吉他。精密、动力感；交错切分由单一传动动机扩展成工业合奏。

## 04 奥术派（cyan / cyan）
状态：active_direction
 
玩法：研究卷轴与材料，准备法术；控场、护盾、净化、仪式；多人维持结界或解除诅咒。受准备、消耗、施法条件约束。参考 Iron’s Spells ’n Spellbooks。
 
音乐：印象主义古典 × 神秘室内乐；66–90 BPM（制作起点而非硬限制）。
 
核心配器：竖琴 `aquaticorchestra:harp`、横笛 `aquaticorchestra:flute`、小提琴 `aquaticorchestra:violin`、特雷门琴 `aquaticorchestra:theremin`。
 
主奏：竖琴。优雅深邃，清晰主题与节制的全音阶色彩。

## 05 村镇自治派（yellow / yellow）
状态：active_direction
 
玩法：食物、住处、仓地→NPC真实工作、存取、交易、运输→多个聚落的商道、分工、防卫及物资调度。参考 MineColonies；黄色专长治理，非垄断村民。
 
音乐：欧洲民谣 × 原声爵士；92–112 BPM（制作起点而非硬限制）。
 
核心配器：民谣吉他 `aquaticorchestra:guitar`、竖笛 `aquaticorchestra:recorder`、小提琴 `aquaticorchestra:violin`、手碟 `aquaticorchestra:handpan`。
 
主奏：民谣吉他。亲切、丰收与归属；便于村民演奏的旋律。

## 06 雇佣兵派（gray / gray）
状态：active_direction
 
玩法：独行委托报酬和装备→招募专长成员、薪酬、信誉、据点→大型护送、追捕、冲突委托或地下势力。以契约、信誉、人手扩张为核心，枪械是工具。
 
音乐：黑色电影爵士 × Hard Bop；110–152 BPM（制作起点而非硬限制）。
 
核心配器：中音萨克斯 `aquaticorchestra:saxophone`、小号 `aquaticorchestra:trumpet`、三角钢琴 `aquaticorchestra:grand`、电贝斯 `aquaticorchestra:bass`、架子鼓 `aquaticdrums`。
 
主奏：中音萨克斯。冷酷、潇洒、危险；地下酒馆、契约与佣兵生涯。

## 07 灾厄强盗派（light_blue / starter）
状态：active_direction
 
玩法：灾厄前哨起家，主动争夺商道与村镇物资，战利品回营地，寨群互相补给并面对村镇联合反制。参考 Illager Invasion；不同于接受委托的佣兵。
 
音乐：吉普赛爵士 × 狂野民谣；150–180 BPM（制作起点而非硬限制）。
 
核心配器：民谣吉他 `aquaticorchestra:guitar`、小提琴 `aquaticorchestra:violin`、电贝斯 `aquaticorchestra:bass`、架子鼓 `aquaticdrums`。
 
主奏：民谣吉他。桀骜机敏，快速拨弦与小提琴即兴。

## 08 龙族（pink / pink）
状态：active_direction
 
玩法：玩家自己化龙；幼龙小巢→身体成长、地形起降、吐息、觅食探索护巢→经营巢域，成熟飞行和龙息守护及护送。参考 Dragon Survival；不等于末地派、末影龙Boss或驯龙。
 
音乐：史诗交响 × 浪漫主义古典；76–108 BPM（制作起点而非硬限制）。
 
核心配器：圆号 `aquaticorchestra:horn`、小号 `aquaticorchestra:trumpet`、长号 `aquaticorchestra:trombone`、大提琴 `aquaticorchestra:cello`、架子鼓 `aquaticdrums`。
 
主奏：圆号。远古、自由、壮丽；宽广铜管主题从幼龙成长到翱翔。

## 09 虫族（magenta / magenta）
状态：active_direction
 
玩法：蜜蜂支系授粉育幼扩巢；蜘蛛支系织网攀爬感知护巢。食物巢室→巢室信号分工→采集点、育幼室、巢心网络。蜂群可与邻居互利，蜜蜂不另占色。
 
音乐：极简主义 × 复节奏室内乐；108–132 BPM（制作起点而非硬限制）。
 
核心配器：手碟 `aquaticorchestra:handpan`、采样打击垫 `aquaticorchestra:sampler`、竖琴 `aquaticorchestra:harp`、竖笛 `aquaticorchestra:recorder`、小提琴 `aquaticorchestra:violin`。
 
主奏：手碟。精巧忙碌，层层交织的复节奏。

## 10 亡灵派（brown / brown）
状态：active_direction
 
玩法：感染后继续故事；僵尸→骷髅→灵体→梦魇→摆渡人→死神，依次换玩法（尸群、穿行、暗手、灯笼引魂、送行）。尸潮属亡灵，幽界不复制进阶。
 
音乐：哥特室内乐 × 挽歌爵士；52–76 BPM（制作起点而非硬限制）。
 
核心配器：大提琴 `aquaticorchestra:cello`、三角钢琴 `aquaticorchestra:grand`、圆号 `aquaticorchestra:horn`、特雷门琴 `aquaticorchestra:theremin`。
 
主奏：大提琴。哀伤、尊严、释然；恐惧发展为庄重送行。

## 11 异变生灵（暂名）（lime / lime）
状态：active_direction_name_provisional
 
玩法：狼人嗅迹、四足运动、协作；吸血鬼夜行、蝠形或血雾并规划日间安全。中后期血统关系、领地与庇护所，不强设统一王国军。猎人为职业，苦力怕等野生生灵归绿色。
 
音乐：暗色探戈 × 哥特爵士；96–124 BPM（制作起点而非硬限制）。
 
核心配器：小提琴 `aquaticorchestra:violin`、大提琴 `aquaticorchestra:cello`、三角钢琴 `aquaticorchestra:grand`、电贝斯 `aquaticorchestra:bass`、架子鼓 `aquaticdrums`。
 
主奏：小提琴。优雅与野性；吸血鬼探戈、狼人粗犷节奏，共享旋律。

## 12 自然混沌派（green / green）
状态：active_direction
 
玩法：没有国王或统一军团；野生生灵依环境习性生存，独行打猎、迁徙、避敌、短时合作，非同一统治。终局适应生态而非森林帝国；暮色森林仅探索地区。
 
音乐：自然民谣 × 即兴世界音乐；70–105 BPM（制作起点而非硬限制）。
 
核心配器：横笛 `aquaticorchestra:flute`、民谣吉他 `aquaticorchestra:guitar`、手碟 `aquaticorchestra:handpan`、大提琴 `aquaticorchestra:cello`。
 
主奏：横笛。野生、自由；自然呼吸和开放调式。

## 13 下界派（red / red）
状态：active_direction
 
玩法：耐热装备、交换、安全锚点→猪灵贸易与跨熔岩运输→堡垒通道、凋灵仪式及高风险补给线。原版下界核心，扩展仅地貌内容参考。
 
音乐：重型摇滚 × 铜管战曲；125–160 BPM（制作起点而非硬限制）。
 
核心配器：电吉他 `aquaticorchestra:electric`、电贝斯 `aquaticorchestra:bass`、长号 `aquaticorchestra:trombone`、小号 `aquaticorchestra:trumpet`、架子鼓 `aquaticdrums`。
 
主奏：电吉他。炽热顽强；重型律动配铜管旋律。

## 14 末地派（purple / purple）
状态：active_direction
 
玩法：安全落脚、珍珠移动或滑翔→末地城勘察、回程锚点和补给岛→队友可重复走通的浮岛航线与遗迹回收。参考 Stellarity；与粉红化龙线不同。
 
音乐：空间氛围音乐 × 迷幻爵士；60–92 BPM（制作起点而非硬限制）。
 
核心配器：特雷门琴 `aquaticorchestra:theremin`、随身贝壳电子琴 `aquaticorchestra:piano`、竖琴 `aquaticorchestra:harp`、电吉他 `aquaticorchestra:electric`。
 
主奏：特雷门琴。孤独、辽阔、失重；延迟回声、悬置和声。

## 15 幽界派（black / black）
状态：active_direction
 
玩法：通过声音、震动、黑暗辨路，学习何时停；探索古城护送队友，建立可重复无声路线，接回队伍与遗物。参考 Deeper and Darker；不等于邪恶或尸潮，区别于下界补给耐热。
 
音乐：Dark Ambient × 实验室内乐；40–65 BPM（制作起点而非硬限制）。
 
核心配器：大提琴 `aquaticorchestra:cello`、特雷门琴 `aquaticorchestra:theremin`、采样打击垫 `aquaticorchestra:sampler`。
 
主奏：大提琴。寂静、警觉；声音和沉默均参与结构。

## 16 星墨画庭（候选）（light_gray / light_gray）
状态：reserved_with_candidate
 
玩法：正式淡灰预留席：无专属NPC、终局或主模组。候选画师派以星墨灵为核心：一阶双面纸人沿墙棱移动；二阶左调色板右画笔，方块/实体画板作画；三阶空中笔画实体交互；四阶画世界并无缝进入；五阶画境铺进现实（领域展开）；六阶连真实可见星星画星座。以亲手作画改变空间，与青色咒语施法区分。未批准前星墨灵保持独立种族线。
 
音乐：印象派钢琴 × 法式抒情爵士；76–100 BPM（制作起点而非硬限制）。
 
核心配器：三角钢琴 `aquaticorchestra:grand`、竖琴 `aquaticorchestra:harp`、小提琴 `aquaticorchestra:violin`、手碟 `aquaticorchestra:handpan`。
 
主奏：三角钢琴。梦幻、童真、创造力；笔画般的动机逐层展开。

## 统一音乐制作规则
- 总主题：用户已选定《万物归一》昼夜两版，详见 [总主题曲归档](ONE-GOD-MAIN-THEME.md)。目标为钢琴主导的七重奏室内乐爵士与抒情芭乐，实际音色以成品为准；表达十六阵营纷争后从独占到共存的觉醒。
- 总主题选曲已由用户确认；尚未实际转录2–4小节共同动机。各派可在不同调式、节奏、配器下隐藏或重现经确认的动机，不强行使全部曲子都是爵士。
- 每派音乐需要独立主题、环境循环、战斗/危机变奏、归来/解脱变奏；共享动机不替代阵营独立旋律。世界音乐不等于技能施法：海洋派玩家自由演奏与施法判定隔离。
- 按现有18类乐器设计：aquaticorchestra 17件物品以及 aquaticdrums 独立架子鼓。圣乐合唱/额外管弦乐、电子音色等若后续需要扩充应独立审批，不宣称已有。现有钢琴、弦乐、鼓等原音源未在本轮重新提取或逐件试听。
- 先做60–90秒主题样稿验收主旋律与配器，正式版再扩展，分轨输出 MIDI、WAV、OGG 与循环点。技术检测不得代替真实听感验收。禁止机械齐按所有和弦、随机不协和音、持续全乐器同奏、无动机的音阶堆叠。自然错位触键、分解和弦、力度、踏板、连奏和必要留白；爵士终止可开放，但曲式必须完整。
- 音乐风格、速度、曲名、配器均为当前制作方向，不代表已经制作音频或实现运行时功能。
