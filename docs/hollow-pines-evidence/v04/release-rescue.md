# v0.4 独立发布修复

**最终结果：本路径已在生产run49960116052成功运行，正式提交49af52c8764b585e5c383225a6a505ad8697d2dc；HTTP与现场浏览器验收均已通过，见目录README、online-resources.json和online-browser.json。下文保留实现与校验过程。**

第一次完整发布49949672394在未改动的Werewolf/Warden检查失败，未部署。此修复仅处理枯松林的发布路径，不修其他项目，也不接受失败构建包。

## 保留线上其他页面

继续使用现有deploy-viewer.yml、pages-model-viewer并发组和单一deploy job。仅以hollow-pines:开头的main推送由固定提交的isolated-pages.py分类：quick恢复最近实际部署成功且整个workflow成功的Pages artifact；确认有其他源码变化才走原full；重复版本skip；目标过旧、分叉、元数据不明或已有其他发布时stop。不能因quick失败自动降级。

基线按实际Deploy website步骤完成时间选择，完整分页工作流记录，考虑旧run重跑可能比新run部署更晚。Git tree逐层比对不依赖compare接口的300文件上限。只有Hollow、指定进度/证据文档和严格Git blob pin匹配的两个workflow改动允许快路径。

真实基线ZIP验证digest、长度和安全TAR结构，恢复完整站点。只移除旧hollow-pines并从固定target Git blobs恢复全部游戏文件；构建/测试后重新从原ZIP计算其他目录清单并逐文件对比。运行代码须与目标Git blob相符，构建入口与依赖版本必须可追溯；临时node_modules删除后才能上传。无法核实则停止发布。

## 验证范围

- 冻结YAML的2份解析、首版34段bash语法、6段Python语法及36种路由组合检查通过；旧项目steps/权限/并发设置保留，见release-workflow-review.json。
- 独立审查将两个QA gate实际执行于最终7bcf792真实报告，72checks、WebRTC PASS、两种手机方向、23帧记录通过；这证明gate与既有报告格式兼容，不代替新的CI。
- helper的离线语义测试含真实51,416,448字节Pages ZIP恢复，37项通过，非Hollow16,215文件/64,566,584字节一致；修改站点根入口或目标render.js会失败。Git API与vendor构建输出在此为离线夹具，不冒充真实发布或游戏实测。
- 新预发布与生产quick均必须重新运行本游戏Node、真实Chromium/原生多触点/真实WebRTC/截图动作验收。INCONCLUSIVE联机不允许发布。
- 最终必须记录实际Pages commit、HTTP资源和现场浏览器结果；当时尚未取得线上结果；最终结果见本页开头。

## 下一次

发布提交标题须以hollow-pines:开头。不要手动重复dispatch，不取消其他工作流。此变更不减少正式游戏测试；正常混合项目构建仍执行原全量检查。源码无变化的纯docs归档不会触发Pages。

不活跃的release-candidate/保留早先浅克隆候选及其11项临时仓库测试，仅作过程证据，没有应用到正式workflow，也不声称它已修复Werewolf断言。

## 发布配置校验修正

第一版head85600d的游戏预检49958502912通过（72/72、真实WebRTC PASS、26动作帧），但GitHub独立的workflow校验49958496216在job级env第58/59行拒绝runner.temp表达式。仅YAML解析不等于GitHub上下文语义验证。发现后未合并或发布；已将两个路径的设置移到首个执行步骤，通过真实RUNNER_TEMP写GITHUB_ENV，目录和产物保持原方案。新deploy workflow blob为8a43840d2b59dd878ba3e359183b5b46d327beed，helper相应更新唯一bootstrap pin。

修正后本地37/37（无skip）重跑通过，包含真实ZIP恢复与篡改拒绝，19.323秒；详见release-helper-final-context-test.json。后续新head5484d79的真实游戏预检49959458865通过，随后合并并以完整生产run49960116052成功部署，未拿先前head成功代替。
