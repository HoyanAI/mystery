# 后端增删改查的写法

## 参照文件

写之前先读这一组，它是本仓库最标准的一套增删改查：

| 层 | 文件（都在 `sparkone-modules/sparkone-system/src/main/java/org/dromara/system/` 下） |
|---|---|
| 接口 | `controller/system/SysPostController.java` |
| 服务 | `service/ISysPostService.java`、`service/impl/SysPostServiceImpl.java` |
| Mapper | `mapper/SysPostMapper.java`，XML 在 `src/main/resources/mapper/system/SysPostMapper.xml` |
| 实体 | `domain/SysPost.java` |
| 入参 | `domain/bo/SysPostBo.java` |
| 返回 | `domain/vo/SysPostVo.java` |

涉及租户切换的写法看 `controller/system/SysTenantController.java`。

## 三种对象

| 对象 | 继承 | 关键注解 | 用途 |
|---|---|---|---|
| 实体 `Xxx` | 租户级表继承 `TenantEntity`；平台级表继承 `BaseEntity` | `@TableName`、主键上 `@TableId` | 对应一张表。创建人、创建时间、更新人、更新时间由框架自动填充，不要手工赋值 |
| 入参 `XxxBo` | `BaseEntity` | `@AutoMapper(target = Xxx.class, reverseConvertGenerate = false)`；字段上写校验注解，校验信息用中文 | 接收新增、修改、查询的参数 |
| 返回 `XxxVo` | 实现 `Serializable` | `@AutoMapper(target = Xxx.class)`；要导出的字段加 `@ExcelProperty`，类上加 `@ExcelIgnoreUnannotated` | 返回给前端和导出 |

对象之间的转换用 `MapstructUtils.convert(bo, Xxx.class)`，不要手写逐字段赋值。

主键是雪花算法生成的长整数。前端拿到的是字符串或数字，接口定义里类型写 `number | string`。

## 接口

```java
@Validated
@RequiredArgsConstructor
@RestController
@RequestMapping("/模块/资源")
public class XxxController extends BaseController {
```

| 操作 | 方法与路径 | 权限码 | 其他注解 | 返回 |
|---|---|---|---|---|
| 分页列表 | `GET /list`，参数 `XxxBo` 和 `PageQuery` | `模块:资源:list` | | `TableDataInfo<XxxVo>` |
| 详情 | `GET /{id}` | `模块:资源:query` | | `R<XxxVo>` |
| 新增 | `POST`，`@Validated @RequestBody XxxBo` | `模块:资源:add` | `@Log(title, businessType = BusinessType.INSERT)`，可加 `@RepeatSubmit` | `R<Void>`，用 `toAjax(...)` |
| 修改 | `PUT` | `模块:资源:edit` | `@Log(... UPDATE)` | `R<Void>` |
| 删除 | `DELETE /{ids}`，参数 `Long[]` | `模块:资源:remove` | `@Log(... DELETE)` | `R<Void>` |
| 导出 | `POST /export` | `模块:资源:export` | `@Log(... EXPORT)` | 无返回值，用 `ExcelUtil.exportExcel(...)` 写响应 |

- 每个接口都要有 `@SaCheckPermission`。
- 唯一性等前置检查失败时返回 `R.fail("中文提示")`；业务过程中的错误抛 `ServiceException`。不要返回英文提示，不要把异常堆栈暴露给前端。
- 类和每个方法都写注释，接口文档是从注释生成的。

## 服务

- 接口名 `IXxxService`，实现 `XxxServiceImpl`，用 `@RequiredArgsConstructor` 注入。Mapper 字段习惯命名为 `baseMapper`。
- 查询条件集中写在一个私有方法 `buildQueryWrapper(XxxBo bo)` 里，用 `LambdaQueryWrapper`，每个条件带上非空判断。
- 分页：`baseMapper.selectVoPage(pageQuery.build(), wrapper)` 或自定义的分页方法，再用 `TableDataInfo.build(page)` 包装。
- 写操作涉及多张表时加 `@Transactional(rollbackFor = Exception.class)`。
- 需要缓存时用 `@Cacheable` 和 `CacheUtils`，缓存名统一定义成常量。

## Mapper

- 继承 `BaseMapperPlus<Xxx, XxxVo>`，单表查询用它自带的 `selectVoList`、`selectVoPage`、`selectVoById`。
- 只有联表或复杂查询才写 XML。
- 需要按部门或本人限制数据范围时，在 Mapper 方法上加 `@DataPermission`，写法照 `SysPostMapper`。
- Mapper 里不写业务判断。

## 多租户

- 租户级表不要手写租户条件，框架会自动加。
- 跨租户读取用 `TenantHelper.ignore(() -> ...)`，只包住那一次查询。
- 以指定租户身份执行用 `TenantHelper.dynamic(tenantId, () -> ...)`。
- 用 `JdbcTemplate` 时框架不会加租户条件，必须自己在 SQL 里写。参照 `sparkone-admin` 里的 `DashboardOverviewService`。
- 访问员端的接口是特例：访问员不属于任何租户，这类接口固定按访问员本人标识查询并跨租户，要单独做“只能查自己”的检查。具体方案见 `docs/mystery/02-实体与闭环梳理.md` 第 4.3 节，实现前先确认。

## 敏感数据

- 身份证号等字段在实体上加 `@EncryptField` 加密存储，返回对象上加 `@Sensitive` 脱敏。
- 新增的密钥类字段名要加进 `SystemConstants.EXCLUDE_PROPERTIES`，否则会出现在操作日志里。

## 测试

- 测试类放模块的 `src/test/java`，类上必须加 `@Tag("dev")`，否则不会被执行。
- 不依赖数据库和 Redis 的逻辑写纯单元测试。不要直接对 `CacheUtils` 做静态模拟，它的初始化依赖 Spring 环境。
- 依赖外部库的测试用 `@EnabledIfEnvironmentVariable` 限定，没有环境变量时自动跳过。
