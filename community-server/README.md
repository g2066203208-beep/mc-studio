# 建筑社区服务端
Node 22 + SQLite，独立于 GitHub Pages。访客会话随机 token，仅哈希入库；浏览器保留身份，不再保存假点赞/评论。点赞、收藏、分享（同一用户同一蓝图去重），公开评论、蓝图聊天室（3 秒轮询），删除自己的消息与举报。收藏列表仅本人可查。访客身份目前不跨设备同步，未接 OAuth；举报入库但管理员审核界面尚未实现。

## 本地验证
`node community-server/test.mjs`
两个独立会话测试共享数据、私有收藏、重复点赞、删除权限、CORS 与数据库重启持久化。

## 部署
Railway 从本仓库部署服务，Root Directory = /community-server，使用 Dockerfile。
挂载持久卷到 /data；环境变量 DB_PATH=/data/community.sqlite，ALLOWED_ORIGINS=https://g2066203208-beep.github.io。
为服务生成 HTTPS 域名；先检查 /health 返回 ok。
GitHub 仓库 Actions variable COMMUNITY_API_URL 设置为该 HTTPS 服务域名（不是密钥），重新发布 Pages。
服务器部署需要账户授权及持久存储；GitHub Actions 仅用于验证，不是常驻服务器。
不要将任何 Railway token、用户 token 或 SQLite 数据库提交到公开仓库。
新增蓝图后 BLUEPRINT_IDS 同步更新；公开使用前需要完善审核、账户恢复、IP 级反滥用及备份。当前仅游客 MVP。
