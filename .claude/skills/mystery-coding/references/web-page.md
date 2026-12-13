# 后台前端页面（web）

技术栈：Vue 3、TypeScript、Element Plus、Pinia、Vite。包管理器只用 pnpm，版本以 `web/package.json` 的 `packageManager` 为准。

## 参照文件

| 内容 | 文件（都在 `web/src/` 下） |
|---|---|
| 接口定义 | `api/system/post/index.ts`、`api/system/post/types.ts` |
| 列表加弹窗的标准页面 | `views/system/post/index.vue` |
| 请求封装 | `utils/request.ts` |
| 页面公共组件 | `components/common/PageHeader.vue`、`SurfaceCard.vue`、`EmptyState.vue`、`StatTile.vue` |
| 首页概览 | `views/dashboard/DashboardPanel.vue` |

## 目录约定

一个资源对应三样东西，路径保持一致：

```
src/api/<模块>/<资源>/index.ts     接口函数
src/api/<模块>/<资源>/types.ts     类型
src/views/<模块>/<资源>/index.vue  页面
```

页面路径必须与菜单表里的 `component` 字段一致，例如菜单写 `mystery/store/index`，页面就是 `src/views/mystery/store/index.vue`。路由不在前端写，由后端按菜单下发。

## 接口定义

- 每个资源三种类型：`XxxVO`（返回，继承 `BaseEntity`）、`XxxForm`（表单）、`XxxQuery`（查询，继承 `PageQuery`）。`BaseEntity` 和 `PageQuery` 是全局类型，不用导入。
- 主键类型写 `number | string`。
- 函数命名：`listXxx`、`getXxx`、`addXxx`、`updateXxx`、`delXxx`。
- 一律通过 `@/utils/request` 发请求，不要直接用 axios。请求头里的客户端标识、登录令牌、语言由它统一加。
- 路径不带环境前缀，直接写 `/模块/资源/...`。
- 需要加密传输的接口在请求头加 `isEncrypt: true`，并与后端的 `@ApiEncrypt` 对应。

## 页面写法

- `<script setup name="页面名" lang="ts">`。`name` 要写，标签页缓存靠它。
- `ref`、`reactive`、`onMounted` 等 Vue 接口和 Element Plus 组件是自动导入的，不用写导入语句。
- 页面结构：最外层 `<div class="app-container p-2">`，标题用 `PageHeader`，查询区和表格区各用一个 `SurfaceCard`。
- 页面状态照参照页面的写法：`loading`、`showSearch`、`ids`、`single`、`multiple`、`total`、`dialog`，表单和查询参数放在一个 `reactive<PageData<XxxForm, XxxQuery>>` 里，用 `toRefs` 解出 `form`、`queryParams`、`rules`。
- 方法命名：`getList`、`handleQuery`、`resetQuery`、`handleSelectionChange`、`handleAdd`、`handleUpdate`、`submitForm`、`handleDelete`、`handleExport`、`reset`、`cancel`。

常用能力：

| 需求 | 写法 |
|---|---|
| 按钮权限 | `v-hasPermi="['模块:资源:add']"`，权限码与后端和菜单一致 |
| 字典 | `const { 字典类型 } = toRefs<any>(proxy?.useDict('字典类型'))`，显示用 `<dict-tag :options="..." :value="..." />` |
| 提示与确认 | `proxy?.$modal.msgSuccess(...)`、`await proxy?.$modal.confirm(...)` |
| 导出 | `proxy?.download('模块/资源/export', { ...queryParams.value }, 文件名)` |
| 分页 | `<pagination>` 组件，绑定 `queryParams.pageNum` 和 `pageSize` |
| 列的显隐与刷新 | `<right-toolbar>` |
| 空状态 | `EmptyState` |

`proxy` 的取法：`const { proxy } = getCurrentInstance() as ComponentInternalInstance;`

## 样式

- 优先用 Element Plus 组件和已有的公共组件，不要自己重画卡片、标题、空状态。
- 间距等用原子类（项目接了 UnoCSS），例如 `p-2`、`mt-2`。
- 不要在页面里写死主题色，用已有的样式变量。

## 多租户与品牌

- 后台按子域名识别租户。本地开发没有子域名时，用环境变量 `VITE_DEV_TENANT_CODE` 或浏览器本地存储指定租户代码，逻辑在 `utils/tenant.ts`。
- 租户品牌（名称、标志）来自 `store/modules/currentTenantBrand.ts`，页面里不要写死产品名。
- 超级管理员切换租户的状态在 `store/modules/dynamicTenant.ts`。

## 问卷设计器

设计器是特例，方案见 `docs/mystery/05-问卷模块方案_form-create.md`。它会引入额外的组件库，必须放在独立的页面里并按需加载，不要让其他页面的打包体积受影响。

## 测试与校验

- 工具函数和关键逻辑写 Vitest 测试，放在同级的 `__tests__/` 目录。
- 校验：`script/ci/ci.sh web`。它会安装依赖、跑测试、做生产构建和依赖审计。
- 新增依赖前先确认现有依赖里没有同类的。新增后要提交 `pnpm-lock.yaml`。
