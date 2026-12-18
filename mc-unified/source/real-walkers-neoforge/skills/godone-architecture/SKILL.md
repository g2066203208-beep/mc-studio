---
name: godone-architecture
description: Design or audit generated Godone buildings. Use for a house, commercial or civic facade, roof, entry, NPC access, or checks for unsupported fixtures and generation defects.
---
# Godone 建筑工法

1. **先用途和路线，再外观。** 把路口、门、楼梯、工作台、床、交货点画在一张平面上，分别标记人走的路和工作位。先保证入门、转角和楼梯的脚下及头顶空间。装饰不得缩水净空，也不得替换已登记的功能方块。
2. **用体块决定轮廓。** 先搭平面、两层体块和一条主屋脊；确认从街上斜看读得出入口，再加偏侧小山墙或突出的一间。主屋面要能覆盖该遮住的房间；老虎窗应接回主屋面，不在空中单独摆一圈。
3. **再安排墙的前后和承托。** 门退进一格看得到厚度；窗位置对应室内用途；粗梁沿楼层和跨间，大面墙只使用少量材质。吊灯挂到梁或合格的链条，花盆立在上表面真的到顶的台面。不要把半砖、楼梯或玻璃当完整墙面。
4. **把学到的做法写成参数和检查。** 发新版前读 [生成验收](references/generation-qa.md)。区分硬门槛与风格选项；支持/净空阈值放在 `ArchitectureChecks.Rules`，配色和屋顶转换只属于具体的房型。发现问题记录真实方块坐标、规则、修前和修后，不用在正式存档里临时补方块来掩盖生成器缺陷。
5. **验收不偷换。** 选一个同种子对照和不同朝向，检查生成日志与存档，再从街上看侧前方和室内。房子有门不等于 NPC 会开门；有床不等于从楼上能走到街道。必须分开记录“方块已生成”“可通行”“NPC 行为实测”“外观已看”。
