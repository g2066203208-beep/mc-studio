# 猫族与兔人的方块耳尾

参考 [Mojang 猫的模型](https://github.com/Mojang/bedrock-samples/blob/main/resource_pack/models/entity/cat.geo.json) 中分前后节的细尾，以及 [Mojang 兔子的走跳动画](https://github.com/Mojang/bedrock-samples/blob/main/resource_pack/animations/rabbit.animation.json) 中左右耳独立、随跳跃改变俯仰的做法。没有随 Godone 分发原模型、贴图、关键帧或数据表。

- 猫：短而宽的耳根，耳尖小幅独立转动。四段向上勾起的方块细尾沿真实步相摆动，尾尖落后于尾根。
- 兔：更长的三段方片耳，蹲下和起落都改变耳朵的折角；尾巴是贴着腰后的叠块短尾，不使用狐或猫的长尾骨架。
- 在 Godone 玩家和居民的原生骨架上渲染，不改变皮肤、身份、信仰或原存档。动作是渲染层，不会替游戏移动角色。
