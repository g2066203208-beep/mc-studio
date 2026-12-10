# 竖笛音频验证包 / Wooden recorder pilot

真实 Venus 木制竖笛，由 Eugene Vlaskin 于 2018 年为 FreePats 演奏录制，后期 Roberto；使用于 2020-12-05 发布的 [FreePats Wooden Recorder](https://freepats.zenvoid.org/Wind/recorder.html)。授权 CC0 1.0，授权文本随试验包附带。源归档 SHA‑256：`871910afe843f90b604acb6acca99697afd0113d4cb0871a93c7660cebab30f1`。

处理：FFmpeg 转码为 44.1 kHz 单声道 Ogg Vorbis，`-ac 1 -ar 44100 -c:a libvorbis -q:a 4`。未加入合成音、混响，未裁前后段或调整音高。34 份实录、17 个根音各有两条交替录音，共 88.59 秒。

| 版本 | 文件总字节（只计声音文件） |
| --- | ---: |
| 原始 FLAC | 9,421,097 |
| Ogg Vorbis Q4（试验包） | 810,110 |
| Ogg Vorbis Q2（仅测试，未收录） | 715,078 |

Q4 比原始 FLAC 小 91.4%；但若预解码并保留全部 PCM16，约 7.45 MiB，不含播放器、OpenAL 缓冲及缓存管理开销。原始 SFZ 摘录仅供检查原录音根音映射和循环点，不能直接驱动此音频包：源 FLAC 路径未改，循环点基于 48 kHz，需按 44.1÷48 换算并重新对齐/试听，不能直接沿用整数或整文件循环。

仅验证所有文件可解码、尺寸和格式；未做盲听、循环听感或 Minecraft 实机测试。此包只有竖笛，不代表全套 18 件采样或运行时已完成。

## 带余量的复测版
在编码前加 `-af volume=-1.5dB`，避免 Vorbis 解码后的峰值超过满刻度。
34 个文件合计 807,587 字节（比原始 FLAC 小约 91.4%）。逐文件解码为浮点
PCM 实测峰值最大 0.86944，没有样本超过 1.0。保留原来的音高、采样和处理限制；
仍不代表游戏内音色、循环或缓存已经完成验收。
