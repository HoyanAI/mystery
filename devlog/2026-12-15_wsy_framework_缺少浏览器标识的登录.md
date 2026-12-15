# 2026-12-15 | framework | 缺少浏览器标识时保留登录和审计

- 作者：wsy
- 模块：framework
- 影响路径：`sparkone-admin` 的 `UserActionListener`、`LoginAuditSnapshotTest` 和 `sparkone-system` 的 `SysLogininforServiceImpl`
- 关键词：BUG-005、User-Agent、在线用户、登录日志

## 复现与原因

- ST01.04 准备首个实名样本时，访问员用正确密码登录，缺少 User-Agent 就返回业务 500。原账号仅补上 Firefox 标识后登录成功。
- Hutool 对缺失或空白的 User-Agent 返回 null。同步登录监听器先读取浏览器名称，抛异常后未发布事件，也未更新登录时间。异步审计若收到同样的请求快照，读取操作系统名称时也会失败。

## 修复与验证

- 两处都在解析前把空白值替换为 Unknown，已有浏览器标识仍按原值解析。认证条件、客户端编号和事件快照时机不变。
- `LoginAuditSnapshotTest` 分别检查访问员登录后发布事件并更新本人登录时间、审计入库前的状态与浏览器和操作系统字段。两项修复前均抛空指针，修复后通过，原有 Firefox 失败审计仍通过。
- 单测跳过 Redis 写入，拦截审计入库。真实登录和审计复测见[测试台账](../docs/测试问题跟踪.md) BUG-005。
- 已同步 `docs/ARCHITECTURE.md` 系统监控一行，无配置或迁移变更。
