# 2026-12-15 | framework | 注册与登录日志

- 作者：wsy
- 模块：framework
- 影响路径：`sparkone-common` 下的 `SystemConstants`、`GlobalExceptionHandler` 和 `LogininforEvent`，`sparkone-system` 下的 `SysLogininforServiceImpl`
- 关键词：BUG-003、BUG-004、短信验证码、rejected value、request recycled、登录日志

## 注册校验失败时的日志

- ST01.03 用 5 位和 21 位密码注册，接口都给出了正确提示。检查开发日志时发现，校验异常原文包含输入值，另一路请求摘要还打印了短信码。
- 两处日志分别处理。绑定异常只记错误数，客户端仍收到原有校验提示。把 `smsCode` 加入请求和操作日志共用的敏感字段清单。
- `SensitiveLogParamFilterTest` 用合成标记核对注册与登录的 JSON 请求摘要、校验错误日志和响应。只检查数据库散列或响应内容发现不了这个问题。

## 异步登录记录

- 关闭短信及模拟码后，登录按预期被拒，但这次失败没有入库。容器回收请求后，异步监听器再读请求头就会抛异常。
- 登录、注册和退出沿用已有事件发布方式。`LogininforEvent.setRequest` 在当前线程提取 IP、User-Agent 和客户端编号，监听器只读取这些值，仍异步查询客户端并写日志。
- `LoginAuditSnapshotTest` 在发布所需信息就绪后主动使请求失效，再调用监听器。这样可以稳定重现原问题并检查交给持久层的记录内容。
- 单测未连数据库。真实登录记录的复核条件见 [BUG-004](../docs/测试问题跟踪.md)。

## 同步核对

- 已更新 `docs/ARCHITECTURE.md` 的系统监控与日志模块说明。无新增配置或迁移。
