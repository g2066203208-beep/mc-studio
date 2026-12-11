# 盘潮圆号：本地强吹直音库
- 输入：Iowa Electronic Music Studios 的 Horn.ff 下载包、逐条 SHA-256 审计清单。原始音频和压缩转码均不进入公开源码仓库。
- Bb1–F5（MIDI 34–77）44 条，逐音独立实录，44 条都成功解码。声源仅 FF 直音，不声称含弱吹、弱音器、止音手法或其他奏法，也不做相邻音移调补档。
- 本地候选构建时可设置 AQUATIC_HORN_SOURCE 指向有 horn-ff.zip 和 verified.json 的目录，或直接运行 stage_horn_notes.py <source_dir> <staged_pack_dir>。不设置时行为不变。
- 32 kHz 单声道 Ogg，合计 1,218,192 字节。每个声音事件为 hornnote.ff.<MIDI>。尚未装到唯一正式实例；独立演奏、跟谱、实际起停与客户端录音均待验。
