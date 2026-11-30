# sports-meet-server

胡闹运动会的Spring Boot / WebSocket 后端。

配套仓库：[sports-meet-server](../sports-meet-server)、[sports-meet-front](../sports-meet-front)。开发与部署说明见 [开发进度](docs/开发进度.md) 及 [开发手册](docs/胡闹运动会_流程框架与开发手册_v1.0.md)。

项目作者有权授权的原创代码与文档采用 [Apache License 2.0](LICENSE)，版权声明见 [NOTICE](NOTICE)。第三方依赖、游戏资源、摘录文案及标识的授权范围见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。这些第三方内容不因仓库增加开源协议而获得再分发许可。

部署时复制 `.env.example` 为被 Git 忽略的 `.env`，填写自己的数据库、Redis、管理员密码及两种独立密钥。源码不提供可用的默认密码；已有数据库管理员密码不会被启动配置自动修改。前端联机测试需设置 `ADMIN_PASSWORD`；测试账号密码只供隔离测试环境使用。

本次公开准备的清理范围、验证与平台残留边界见 [公开前审计](docs/公开前安全审计.md)。

个人部署镜像、地址与备案值放在被忽略的 `.env`；公开示例只使用项目标签或保留用途域名。Dockerfile 已恢复原 ACR 基础镜像来源，云端无需新增构建参数。Git 历史清理后，已有 clone 应重新克隆，避免把旧历史重新推入仓库。

公开仓库已移除旧提交序列，以干净初始提交为起点正常记录后续维护提交；原工作副本请重新克隆，不要合并回旧历史。

ACR 自动构建继续以仓库根目录为上下文、直接使用根目录 `Dockerfile`。为保持原构建入口，Dockerfile 保留原基础镜像的非凭证定位地址；不依赖本机 `.env` 或私有文件。运行密码、密钥与部署配置仍从运行环境传入。
