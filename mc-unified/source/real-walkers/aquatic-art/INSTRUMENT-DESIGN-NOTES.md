# 鱼人便携乐器：造型与进游戏分开验收

参考：[Immersive Melodies 官方源码和自定义乐器说明](https://github.com/Luke100000/ImmersiveMelodies#api-and-custom-instruments)；
[作者发布的多人实机图](https://modrinth.com/mod/immersive-melodies/gallery)；
[手持鲁特琴模型](https://github.com/Luke100000/ImmersiveMelodies/blob/1.20.1/common/src/main/resources/assets/immersive_melodies/models/item/lute_hand.json)；
[背包鲁特琴图标定义](https://github.com/Luke100000/ImmersiveMelodies/blob/1.20.1/common/src/main/resources/assets/immersive_melodies/models/item/lute.json)。

原作把库存图标、手持立体模型、演奏动作、音符音色分别处理。本项目借鉴这个拆分，不复制其代码、模型、贴图或歌曲。海洋辨识要通过结构、轮廓和少量亮色完成，不靠把同一个琴身换色。鱼人乐器作品仍以原版史蒂夫／艾利克斯模型的体素比例为准。

当前 `build_instruments.py … --mixed` 生成一字排开的九人检视图：八种乐器加持海螺麦克风的主唱，各出现一次。木吉他有音孔与珠母镶边，电吉他为分叉珊瑚轮廓、贝斯强调长琴颈与拾音器，大提琴用纵向大琴身与斜拉弓区分。鼓槌与四面独立的召唤鼓分层，图中无圆鼓占用真实世界方块的逻辑。电子琴没有琴脚、不放置地面。

预览是编辑用模型和静态握姿。后续分别验：两种臂宽的第一／第三人称手持姿势，键／弦／弓实际接触，能听出不同乐器及音高，分身同拍，独立召唤鼓只在服务端生成和回收。没有为这轮实现演奏、伤害、合奏或召唤。
