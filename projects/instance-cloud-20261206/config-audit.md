# 云实例配置导出与隐私筛查

- `config-overlay.zip` 直接展开到独立实例的根目录。包括 93 个现行配置与 `options.txt`，逐文件 SHA-256 见 `config-manifest.json`。空的 `defaultconfigs/`、`resourcepacks/` 和 LDLib 资产目录也记录、保留；实际实例没有 KubeJS 目录，没有任何作为独立资源包安装的文件。
- 车万女仆的 LLM/STT/TTS 三个 JSON 保留公共供应商结构和非私有模型设置，但关闭所有供应商，明确清空密钥、请求头、私人服务地址、参考音频、提示词和个别声音标识，避免任何外发或附带私人配置。未导出账号文件、令牌、缓存、存档及日志。Iris 配置中的本机保存时间注释去除；入库版本保留光影开关和其他实际设置。
- 不复制已弃用的 .bak、Sodium 本机硬件指纹、世界级 JEI 状态输出目录及 SableLife 空白生成声音包；它们不是源配置且会按需重新生成。
- 独立安装并启用的唯一光影是 [Complementary Reimagined r5.10](https://modrinth.com/shader/complementary-reimagined/version/r5.10)。本地 ZIP 的文件名、字节数与 SHA-1 逐一吻合 Modrinth 的对应文件，SHA-256 也见 manifest。按光影自己的许可，不在 GitHub 直接上传 ZIP，只引用官方授权来源；安装端下载后核对哈希。
- `tlm_custom_pack/` 看起来是用户资源包，但逐项校验发现 1,260 个文件与当前车万女仆 JAR 内置默认包完全相同；让模组重新生成，不重复分发素材。`patched_shaders/` 的 29 个文件是 Iris/Veil 对加载中光影的生成结果，不是用户源配置。
