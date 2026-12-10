# 水族乐器：确认的 13 个三维物品

Minecraft 1.21.1 / NeoForge 21.1.268。进入创造模式的「水族乐器」标签页，也可以在游戏聊天栏输入 `/give @s aquaticorchestra:trumpet`（示例：小号），按 F5 查看手持三维模型。

| 物品 ID | 造型 |
|---|---|
| `electric` | 礁脊电吉他 |
| `bass` | 深海贝斯 |
| `harp` | 潮汐竖琴 |
| `flute` | 珊瑚横笛 |
| `recorder` | 贝白竖笛 |
| `trumpet` | 珊瑚铜小号 |
| `trombone` | 潮痕长号 |
| `horn` | 盘潮圆号 |
| `saxophone` | 中音萨克斯 |
| `grand` | 珠母三角钢琴 |
| `piano` | 随身贝壳电子琴 |
| `sampler` | 海玻璃采样打击垫 |
| `theremin` | 海螺特雷门琴 |

这版提供注册、库存与手持模型，不包含演奏、声音、可放置大型实体或自定义手部动画。原稿有争议的木吉他、小提琴、大提琴、鼓、手碟不包含在本包中。

用 `mc-unified/bin/build-aquatic-instruments.sh` 构建，构建过程会调用 Minecraft 自己的模型解析器并检查全部 13 份模型与纹理。使用 Blender 重导：从工作区根目录运行
```sh
blender -b deliverables/aquatic-orchestra-18/Aquatic-Orchestra-18.blend -t 2 \
  -P mc-unified/source/real-walkers/aquatic-instruments-runtime/export_items.py
```
导出包括多件组成的大钢琴、采样台、特雷门琴；等比缩放并同色合并相邻体素。不同源物体在完全相同的一个像素格内若颜色重叠，子附件显色优先；导出统计记录这些重叠数量。
