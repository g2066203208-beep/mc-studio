---
name: ysm-character-modeling
description: 现代 YSM / Blockbench 人物建模与网页真3D验收。用于坚守者娘、狼人、动漫人物等；不适用车辆专用建模。
---
# YSM 角色建模工作室 Skill

## 先检查工具，不能假装调用
优先使用真实 Blockbench / YSM 编辑器，或可验证的 Bedrock 几何生成器与本地渲染器。检查是否连接可写 Blockbench MCP；没有连接则标记限制，使用标准模型文件的离线流程，不得谎称运行了编辑器。Three.js 是预览器，不是模型源文件。不得直接发布未经过美术检查的 JS 方块集合。

## 原始参考
- yan-mc/blockbench-ysm-agent: https://github.com/yan-mc/blockbench-ysm-agent/blob/main/packages/dsh-blockbench-agent/skills/blockbench-ysm-artist.md
- sosadly/blockbench-mcp: https://github.com/sosadly/blockbench-mcp/blob/main/skills/blockbench-mcp-modeling/SKILL.md
- YSM 格式: https://github.com/YesSteveModel/YSM-Wiki-Issues/blob/main/docs/en/notes/wiki/Model%20Format%20Description.md
- 可编辑 CC BY 4.0 参考工程: https://github.com/linxiting890/YSM-Reme ，仅学习构造，不把角色资产改色冒充新作。
- 2026-12-11 实际读取该工程 models/main.json，blob b660fd8482d3e726c56ea527f29dada5f65ddbb5：168 骨骼、679 体块，593 体块存在非零旋转；128×128 纹理，同时采用盒式及逐面 UV。数字是具体例子，不是新模型的指标。
- 上游手册与工具有各自许可证；本文件为工作室原创流程摘要，不复制第三方模型、参考图或源代码。

## 关卡式流程
1. 建立参考清单。优先原作者的同一服装版本，搜索正侧背和局部实拍。逐图确认身份，排除其它版本。记录来源、许可、可见部位与遮挡；没有可靠背面时注明推断。
2. 建立 reference sheet 与比例规范。固定取景和统一像素单位，测量头宽/高、肩宽、躯干、裙摆、臂和道具相对尺寸。从图像采样配色。将发束、脸、服装、感知角、手套、提灯拆分为独立部件；无法进行图像分割时说明降级。
3. 先建可编辑骨架和主剪影。骨骼层级、pivot、旋转轴、统一网格尺度先确定；输出 Bedrock geometry JSON 或 .bbmodel，检查正面、侧面、背面、斜前方。发丝与裙摆使用有方向的薄块、渐变转角与连续内衬，避免环形竖片和机械堆块。模型数量不得作为质量指标。
4. 逐面 UV 与真实 PNG 图集。按部件绘制像素色块、边缘阴影、材质和高光；独立发光层，不用通用重复条纹冒充美术。必须检查翻转、接缝、重叠、拉伸与纹理密度。
5. 分组隔离验收：头脸、头发、感知角、上身、裙、手脚、巨手、灯笼。旋转各关节确认连接、无遮挡错误和穿插。提供同角度近景、三视图、实际源文件；不使用 AI 图冒充模型截图。
6. 动画独立保存，验证待机、视线/表情、摆动、道具、骨骼继承；不能用纯浏览器模拟证明 Minecraft 游戏兼容。
7. 发布之前必须实际打开本轮渲染图，与参考并排目视确认轮廓、配色、局部和动作。测试脚本通过只代表功能通过。不能看图或不能运行渲染时，停在隔离分支，报告未验收；不得将未审查作品替换正式页面。
8. 每轮提交模型源文件、纹理、动画、来源/许可、渲染证据和验收结果。保留上一可用版本；网页仅加载真实模型，不把网页代码当作唯一建模资产。

## 坚守者娘 V3 返工
V1/V2 被用户明确拒绝。不可在旧 JS 方块上继续随意加装饰。首要任务是重新建立原作者多角度参考、分割部件并确定比例；缺失参考不得用未经核实的美术猜测冒充还原。正式角色页面不得因 V3 的实验而被覆盖。没有经过实际可视验收的模型，不称为完成。
