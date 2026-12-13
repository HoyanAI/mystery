# 接口层

接口层负责业务规则、状态流转、隔离和权限。公共客户端是 `scripts/sparkone_api.py`，只依赖 Python 标准库。测试脚本放在 `target/qa/runs/<runId>/scripts/` 这类不入库的位置，不写进产品目录。

```python
import sys; sys.path.insert(0, '<skill>/scripts')
from sparkone_api import Api, biz_ok, biz_error

a = Api.login_as('A-admin')           # 账号从 SPARKONE_QA_ACCOUNTS 指向的文件读取
b = Api.login_as('B-admin')

r = a.get('/system/post/list', params={'pageNum': 1, 'pageSize': 10})
biz_ok(r)                             # 同时断言 HTTP 和响应体 code=200

denied = b.delete(f'/system/post/{post_id}')
biz_error(denied)                     # 断言业务被拒绝
biz_ok(a.get(f'/system/post/{post_id}'))   # 再读回，确认数据没被改
```

## 断言规则

1. **HTTP 和业务码分开断言。** 只看 HTTP 200 不够。
2. **写操作要读回。** 用独立请求读回确认已落库。
3. **负例要确认无副作用。** 只看被拒绝不够，还要读回确认数据没变，并核对错误来源是预期的那个（权限、租户或校验），不是碰巧报错。
4. **数值要自己算。** 成绩、统计、`total` 和行数按测试数据独立计算后比较。
5. **列表要带唯一标记。** 用本轮生成的唯一名称过滤，共享库里不依赖总数。
6. **并发要真并发。** 用线程 + barrier 同时发出，再核对业务计数；响应都是 200 或只有一条记录都不能证明只执行了一次。
7. **异步按条件等待。** 轮询业务状态并设上限，记录实际等待时间；超时记 `FAIL` 或 `BLOCKED`，不要固定 sleep。
8. **流式逐事件读取。** 使用 `stream_events` 读 SSE，记录事件格式和结束标记。停止接收不代表后端已取消。

## 隔离矩阵

`I1-IDENTITY` 和各模块的跨租户检查写成数据驱动的矩阵，一次覆盖：

| 维度 | 取值 |
|---|---|
| 身份 | 无 token、错 `clientid`、普通用户、受限账号、本租户管理员、外租户管理员、超管 |
| 操作 | 列表、详情、修改、删除、导出 |
| 资源 | 用户、角色、部门、岗位、字典、文件；后续神访业务资源建成后加行 |

新增模块时加一行资源，不要复制一份脚本。确实不适用的组合要写明原因。

后续新增的业务资源如果只按租户隔离、没有数据权限，矩阵要如实记录现状；是否需要部门或本人隔离属于业务决定，决定之前不要判成通过或失败，在缺陷登记里写明待决定。

## 权限扫描

新增或改动 Controller 时，对照 `/v3/api-docs` 和代码里的 `@SaCheckPermission`，列出没有权限校验的接口，人工确认是否符合设计。原仓库曾出现过权限注解被注释掉的问题，就是这样的类型。扫描结果只是候选，不直接算缺陷。

## 证据

每项保存一份脱敏的 JSON：方法、路径、身份别名、状态、`code`、关键字段。`Authorization`、密码、完整 token 不落盘；大响应只保留关键字段。
