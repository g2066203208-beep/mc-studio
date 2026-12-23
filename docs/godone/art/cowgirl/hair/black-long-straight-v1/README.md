# 黑长直 V1 (V149)

用户确认的黑长直第一版基线。Blender 5.3.1，可编辑 Hair Curves 与 Geometry Nodes；后发、两侧鬓角和刘海三个独立区域，另有三组顺发流的错叠笔触层。使用原人物 V46 头部与表情材质，无额外帽壳。侧面后发竖直下垂，头顶接合做了局部过渡，后续仍可继续美术精修。

## 验证
- 6 个可编辑毛发层，923 根曲线；实际生成 33,438 面，退化面 0。
- 工程独立重新打开通过；完整脸部镜像源为 104 个面。
- 便携版内置材质及贴图。原 4096 浮点 shading ID 采样成 1024 16-bit PNG，便携版本与原版的同一侧视图像素差 MAE=0、RMSE=0。
- SHA256: 55f026a97de89f1dff182b8bbce1e6c7e830c0ab564ac7a79043472458512947

## 来源
Brush-stroke geometry and painterly shader adapted from Blender Studio **OVERGROWN** (Blender 5.3 splash), CC BY 4.0; credit Blender Studio and the project artists. Original project: https://www.blender.org/download/demo-files/ . Adaptations: editable scalp guides, black hair palette, weight masks, oriented/tapered brush profiles, layered strokes, reference-fitting and long straight groom. The official raccoon baked groom itself is not included.
