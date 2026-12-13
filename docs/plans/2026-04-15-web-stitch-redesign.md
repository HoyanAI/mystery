# Web (Admin) Stitch Redesign Implementation Plan

> 本文继承自 SparkOne 仓库，是 web 管理端外壳重做的历史计划。文中提到的 user-ui 令牌文件、Dashboard 等以 mystery 实际代码为准；后台首页在 mystery 中只保留系统级统计，「数据报表」页面已删除。

> **For Claude:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** 将 `web/` 管理端的**外壳 + 基础管理模块**（系统管理 / 租户管理 / Dashboard / Login / Navbar / Sidebar / TagsView）重做为与 user-ui 一致的 Academic Intelligence Framework 设计风格，不改变任何前后端交互契约。

**Architecture:**
- **L2 策略**：令牌 + 外壳全面重做，Element Plus 组件样式只做「主色 / 圆角 / surface」级主题替换，`<el-table>` `<el-form>` `<el-dialog>` 的 **DOM 结构与 props 全部保留不动**，仅在外层套 `SurfaceCard` + `PageHeader` 等通用壳。
- **范围收窄**：只动 **Layout + 系统管理（user/role/menu/dept/dict/config/notice/post/log）+ 租户（tenant/tenantPackage）+ Dashboard + Login**。业务模块视图**全部不动**，仅被动继承主题色（原仓库的考试、学习、知识库问答、语音等业务视图已在 mystery 中删除）。
- **复用 user-ui 令牌**：把 `user-ui/src/styles/tokens.css` 的 CSS 变量搬到 `web/src/assets/styles/tokens.scss`，再和 Element Plus 的 `--el-color-*` 绑定。

**Tech Stack:**
- Vue 3 + Element Plus 2.9.8 + ECharts + vue-router + pinia
- SCSS（既有 `assets/styles/*.scss`）
- Inter + Noto Sans SC（与 user-ui 同步）
- 分支：`next-kb-webui`

---

## 决议摘要（已与用户确认）

| 项 | 决议 |
|---|---|
| 改造层级 | L2（外壳 + 基础管理页） |
| 主色 | 替换 Element Plus 为 `#1A56DB`（Stitch Anchor Blue） |
| 字体 | Inter + Noto Sans SC |
| Stitch 屏参考 | **不依赖**（MCP 断连，直接沿用 Academic Intelligence Framework 令牌） |
| 范围 | Layout / system / tenant / tenantPackage / Dashboard / Login |
| 不改动 | 业务视图（已删除）、`views/monitor/*`、`views/ruoyi-surge/*` |
| 分支 | `next-kb-webui`（当前） |

---

## 范围盘点

### ✅ 本次会改造

| 模块 | 文件 | 动作 |
|---|---|---|
| 登录 | `views/login.vue` | 重做（品牌左屏 + 表单卡片） |
| 注册 | `views/register.vue` | 跟随登录样式做基础对齐 |
| 首页/Dashboard | `views/dashboard.vue` + `views/index.vue` | 重做为 Stitch 卡片仪表盘 |
| 外壳 | `layout/index.vue` + `layout/components/{Navbar,TopBar,Sidebar/*,TagsView,Settings,AppMain,notice}.vue` | 令牌化 + 视觉拉齐 |
| 系统 | `views/system/{user,role,menu,dept,dict,config,notice,post}/index.vue` | 外层 `PageHeader` + `SurfaceCard` 包裹，表格表单不动 |
| 日志 | `views/monitor/logininfor/index.vue`、`views/monitor/operlog/index.vue` | 纳入，同系统模块风格 |
| 租户 | `views/system/tenant/index.vue`、`views/system/tenantPackage/index.vue` | 同系统模块 |
| 客户端 | `views/system/client/index.vue` | 同系统模块 |
| OSS 配置 | `views/system/oss/index.vue` | 同系统模块 |

### ❌ 本次不改动（被动继承主题色）

- 业务视图（原仓库的 `views/ai/*`、`views/sparkone/*`、`views/business/*`，已在 mystery 中删除）
- `views/monitor/server / online / job / cache / druid`（运维类，非"基础管理"）
- `views/ruoyi-surge/*`
- `views/error/*`、`views/redirect/*`

---

## 后端接口盘点

**零接口变更**。所有改造是纯前端视觉。admin 端调用的 `/system/*`、`/monitor/*`、`/system/tenant/*` 等接口**保持原样**。

---

# Stage 0｜基础设施

> 目标：令牌 + 字体 + Element Plus 主题覆盖 + 通用壳组件就绪。本 Stage 完成后，业务页面视觉**已经因主色继承而发生 30% 变化**（所有按钮链接变蓝），但未触业务代码。

## Task 0.1：引入设计令牌

**Files:**
- Create: `web/src/assets/styles/tokens.scss`
- Modify: `web/src/assets/styles/index.scss`（导入新文件 + 覆盖 `--el-color-primary` 块）

**Step 1：新增 tokens.scss**

```scss
// web/src/assets/styles/tokens.scss
// Stitch Academic Intelligence Framework — 与 user-ui 同源
:root {
  // Surface tiers
  --surface: #FBFBFE;
  --surface-container-lowest: #FFFFFF;
  --surface-container-low: #F4F4F8;
  --surface-container: #EDEDF2;
  --surface-container-high: #E6E6EC;

  // Text
  --text-primary: #1A1C1E;
  --text-secondary: #42474E;
  --text-muted: #72787E;

  // Radius
  --radius-sm: 8px;
  --radius-md: 12px;
  --radius-lg: 16px;
  --radius-xl: 24px;
  --radius-full: 9999px;

  // Spacing
  --space-1: 4px;
  --space-2: 8px;
  --space-3: 12px;
  --space-4: 16px;
  --space-5: 24px;
  --space-6: 32px;
  --space-8: 48px;

  // Typography
  --font-sans: 'Inter', 'Noto Sans SC', system-ui, -apple-system, 'PingFang SC', 'Microsoft YaHei', sans-serif;

  // Elevation
  --elev-1: 0 1px 2px rgba(10, 14, 24, 0.04), 0 1px 3px rgba(10, 14, 24, 0.06);
  --elev-2: 0 2px 6px rgba(10, 14, 24, 0.06), 0 4px 12px rgba(10, 14, 24, 0.08);
  --elev-3: 0 4px 12px rgba(10, 14, 24, 0.08), 0 12px 32px rgba(10, 14, 24, 0.10);
}

html.dark {
  --surface: #151518;
  --surface-container-lowest: #1E1E22;
  --surface-container-low: #26262B;
  --surface-container: #2E2E34;
  --surface-container-high: #37373D;
  --text-primary: #E6E6EC;
  --text-secondary: #B5B5BE;
  --text-muted: #8A8A92;
}
```

**Step 2：修改 index.scss**

替换 Element Plus 主色块（第 12-36 行），合并 Stitch 令牌：

```scss
// index.scss 顶部新增
@use './tokens.scss';

// Element Plus 主题覆盖 (Stitch Anchor Blue #1A56DB)
:root {
  --el-color-primary: #1A56DB;
  --el-color-primary-light-3: #4175E0;
  --el-color-primary-light-5: #6B92E8;
  --el-color-primary-light-7: #94AFEF;
  --el-color-primary-light-8: #B7CAF4;
  --el-color-primary-light-9: #E1E9FA;
  --el-color-primary-dark-2: #003FB1;

  // 成功/警告/错误/信息色对齐 Stitch
  --el-color-success: #2E7D32;
  --el-color-warning: #AD3B00;
  --el-color-danger: #B3261E;
  --el-color-info: #72787E;

  --el-font-family: var(--font-sans);
  --el-border-radius-base: 8px;
  --el-border-radius-small: 6px;
  --el-border-radius-round: 9999px;
}

html.dark {
  --el-color-primary: #4175E0;
  --el-color-primary-light-3: #1A56DB;
  --el-color-primary-dark-2: #003FB1;
}
```

**Step 3：验证**

Run: `cd web && npm run dev`（确保本地 8084 已启动或 mock）
Expected: 全站按钮/链接/激活态变蓝；字体切换为 Inter；无控制台报错。

**Step 4：Commit**

```bash
git add web/src/assets/styles/tokens.scss web/src/assets/styles/index.scss
git commit -m "feat(web): apply stitch tokens + blue primary"
```

---

## Task 0.2：引入 Inter + Noto Sans SC 字体

**Files:**
- Modify: `web/index.html`

**Step 1：在 `<head>` 插入**

```html
<link rel="preconnect" href="https://fonts.googleapis.com">
<link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>
<link href="https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600;700&family=Noto+Sans+SC:wght@400;500;700&display=swap" rel="stylesheet">
```

**Step 2：验证**

DevTools → Network 确认字体加载；中文以 Noto Sans SC 渲染。

**Step 3：Commit**

```bash
git commit -m "feat(web): load Inter + Noto Sans SC fonts"
```

---

## Task 0.3：通用壳组件

**Files:**
- Create: `web/src/components/Common/PageHeader.vue`
- Create: `web/src/components/Common/SurfaceCard.vue`
- Create: `web/src/components/Common/StatTile.vue`
- Create: `web/src/components/Common/EmptyState.vue`

**Step 1：`PageHeader.vue`**

```vue
<template>
  <header class="page-header">
    <div class="text">
      <h1>{{ title }}</h1>
      <p v-if="subtitle">{{ subtitle }}</p>
    </div>
    <div v-if="$slots.actions" class="actions"><slot name="actions" /></div>
  </header>
</template>
<script setup lang="ts">
defineProps<{ title: string; subtitle?: string }>()
</script>
<style scoped>
.page-header {
  display: flex; justify-content: space-between; align-items: flex-end;
  gap: var(--space-4); margin-bottom: var(--space-5);
}
.text h1 { font-size: 24px; font-weight: 600; color: var(--text-primary); margin: 0; letter-spacing: -0.01em; }
.text p { font-size: 13px; color: var(--text-muted); margin: 4px 0 0; }
.actions { display: flex; gap: 8px; flex-shrink: 0; }
</style>
```

**Step 2：`SurfaceCard.vue`**

```vue
<template>
  <div class="surface-card" :class="[`tier-${tier}`, { 'no-pad': noPad }]">
    <slot />
  </div>
</template>
<script setup lang="ts">
withDefaults(defineProps<{ tier?: 'lowest' | 'low' | 'base'; noPad?: boolean }>(),
  { tier: 'lowest', noPad: false })
</script>
<style scoped>
.surface-card {
  background: var(--surface-container-lowest);
  border-radius: var(--radius-lg);
  box-shadow: var(--elev-1);
  padding: var(--space-5);
  transition: box-shadow 0.2s;
}
.surface-card.tier-low { background: var(--surface-container-low); }
.surface-card.tier-base { background: var(--surface-container); }
.surface-card.no-pad { padding: 0; }
</style>
```

**Step 3：`StatTile.vue`**

```vue
<template>
  <SurfaceCard tier="lowest" class="stat-tile">
    <span class="label">{{ label }}</span>
    <span class="value">{{ value }}</span>
    <span v-if="hint" class="hint">{{ hint }}</span>
    <div v-if="trend !== undefined" class="trend" :class="trend >= 0 ? 'up' : 'down'">
      {{ trend >= 0 ? '↑' : '↓' }} {{ Math.abs(trend) }}%
    </div>
  </SurfaceCard>
</template>
<script setup lang="ts">
import SurfaceCard from './SurfaceCard.vue'
defineProps<{ label: string; value: string | number; hint?: string; trend?: number }>()
</script>
<style scoped>
.stat-tile { display: flex; flex-direction: column; gap: 4px; position: relative; }
.label { font-size: 13px; color: var(--text-muted); font-weight: 500; }
.value { font-size: 28px; font-weight: 700; color: var(--text-primary); line-height: 1.1; }
.hint { font-size: 11px; color: var(--text-muted); }
.trend { position: absolute; top: 0; right: 0; font-size: 12px; font-weight: 600; padding: 2px 8px; border-radius: var(--radius-full); }
.trend.up { background: rgba(46, 125, 50, 0.12); color: var(--el-color-success); }
.trend.down { background: rgba(179, 38, 30, 0.12); color: var(--el-color-danger); }
</style>
```

**Step 4：`EmptyState.vue`**

```vue
<template>
  <div class="empty-state">
    <div class="empty-icon">{{ icon }}</div>
    <h3>{{ title }}</h3>
    <p v-if="description">{{ description }}</p>
    <slot name="actions" />
  </div>
</template>
<script setup lang="ts">
withDefaults(defineProps<{ icon?: string; title: string; description?: string }>(), { icon: '◯' })
</script>
<style scoped>
.empty-state { text-align: center; padding: 60px 20px; color: var(--text-muted); }
.empty-icon { font-size: 40px; opacity: 0.4; margin-bottom: 12px; }
.empty-state h3 { font-size: 16px; font-weight: 600; color: var(--text-primary); margin: 0 0 6px; }
.empty-state p { font-size: 13px; color: var(--text-muted); margin: 0 0 16px; }
</style>
```

**Step 5：Commit**

```bash
git add web/src/components/Common/
git commit -m "feat(web): add PageHeader/SurfaceCard/StatTile/EmptyState common components"
```

---

## Task 0.4：Login 页重做

**Files:**
- Modify: `web/src/views/login.vue`

**Step 1：参考 user-ui login 的 split-screen 思路**
左品牌渐变 + 右表单卡片；品牌区复用 user-ui 的 Anchor Blue 渐变。保留 `handleLogin` `getCode` `getTenantList` `getCookie` 全部原逻辑不动。

**Step 2：Commit**

```bash
git commit -m "feat(web): restyle login page"
```

## Task 0.5：Register 页对齐

**Files:** `web/src/views/register.vue`

同 Login 风格，保留注册逻辑不动。

Commit: `feat(web): restyle register page`

---

## Task 0.6：Layout 外壳（Navbar + Sidebar + TagsView + AppMain）

**Files:**
- Modify: `web/src/layout/index.vue`
- Modify: `web/src/layout/components/Navbar.vue`
- Modify: `web/src/layout/components/Sidebar/index.vue`
- Modify: `web/src/layout/components/Sidebar/Logo.vue`
- Modify: `web/src/layout/components/Sidebar/SidebarItem.vue`
- Modify: `web/src/layout/components/TagsView/index.vue`
- Modify: `web/src/layout/components/AppMain.vue`
- Modify: `web/src/assets/styles/sidebar.scss`（令牌化）

**Step 1**：Sidebar 背景改为 `--surface-container-lowest`，激活项用 `--el-color-primary` 文字 + `--surface-container` 背景（No-Line）。
**Step 2**：Navbar 去除底边 1px，改 `--elev-1` 阴影分层。
**Step 3**：TagsView tab 用 pill 风格 + `--radius-full`。
**Step 4**：AppMain 背景 `--surface`，内容留白 `--space-6`。

Commit: `refactor(web): restyle layout shell (navbar/sidebar/tagsview/appmain)`

---

## Task 0.7：Settings / TopBar / notice 组件

**Files:**
- Modify: `web/src/layout/components/Settings/index.vue`
- Modify: `web/src/layout/components/TopBar/*.vue`
- Modify: `web/src/layout/components/notice/*.vue`

同令牌化 + 圆角 + 阴影三件套。

Commit: `refactor(web): restyle settings/topbar/notice`

---

# Stage 1｜Dashboard + 系统管理模块

> 原则：**每页 1 个 commit**。每页改造方式固定：
> - 外层 `<PageHeader>` 替换原 `<el-card>`/`<el-alert>` 标题
> - 筛选条套 `<SurfaceCard tier="lowest">`
> - 表格套 `<SurfaceCard no-pad>` 但 `<el-table>` 本身**不改**
> - 原有 `<el-dialog>` / `<el-drawer>` / `<el-form>` / 操作列按钮逻辑**完整保留**
> - 原有 `submitForm` `handleQuery` `resetQuery` `handleDelete` `handleExport` 等方法**零修改**

## Task 1.1：Dashboard

**Files:** `web/src/views/dashboard.vue`、`web/src/views/index.vue`

重做成卡片仪表盘：顶部欢迎条 + 4 个 `StatTile`（用户数 / 租户数 / 在线数 / 今日登录）+ 最近登录日志 + 快捷入口。

Commit: `feat(web): restyle dashboard`

## Task 1.2：系统 → 用户管理

**Files:** `web/src/views/system/user/index.vue`

外层 `PageHeader` + 筛选 `SurfaceCard` + 表格 `SurfaceCard no-pad`；`<el-table>` / `<el-form>` / 导入导出 / 重置密码等所有方法不动。

Commit: `refactor(web): restyle system/user`

## Task 1.3：系统 → 角色管理

**Files:** `web/src/views/system/role/index.vue`

同 1.2 改造模式。

Commit: `refactor(web): restyle system/role`

## Task 1.4：系统 → 菜单管理

**Files:** `web/src/views/system/menu/index.vue`

Commit: `refactor(web): restyle system/menu`

## Task 1.5：系统 → 部门管理

**Files:** `web/src/views/system/dept/index.vue`

Commit: `refactor(web): restyle system/dept`

## Task 1.6：系统 → 岗位管理

**Files:** `web/src/views/system/post/index.vue`

Commit: `refactor(web): restyle system/post`

## Task 1.7：系统 → 字典管理

**Files:**
- `web/src/views/system/dict/index.vue`
- `web/src/views/system/dict/data.vue`

Commit: `refactor(web): restyle system/dict`

## Task 1.8：系统 → 参数配置

**Files:** `web/src/views/system/config/index.vue`

Commit: `refactor(web): restyle system/config`

## Task 1.9：系统 → 通知公告

**Files:** `web/src/views/system/notice/index.vue`

Commit: `refactor(web): restyle system/notice`

## Task 1.10：系统 → 客户端管理

**Files:** `web/src/views/system/client/index.vue`

Commit: `refactor(web): restyle system/client`

## Task 1.11：系统 → OSS 配置

**Files:** `web/src/views/system/oss/index.vue`（如果是目录则 index.vue）

Commit: `refactor(web): restyle system/oss`

## Task 1.12：系统 → 登录日志

**Files:** `web/src/views/monitor/logininfor/index.vue`

Commit: `refactor(web): restyle monitor/logininfor`

## Task 1.13：系统 → 操作日志

**Files:** `web/src/views/monitor/operlog/index.vue`

Commit: `refactor(web): restyle monitor/operlog`

---

# Stage 2｜租户管理

## Task 2.1：租户

**Files:** `web/src/views/system/tenant/index.vue`

同系统模块改造模式。

Commit: `refactor(web): restyle tenant`

## Task 2.2：租户套餐

**Files:** `web/src/views/system/tenantPackage/index.vue`

Commit: `refactor(web): restyle tenant package`

---

# Stage 3｜UI 设计规则文档

## Task 3.1：撰写 UI 设计规则

**Files:**
- Create: `docs/web-ui-guidelines.md`（原仓库计划产出，mystery 未收录）

内容纲要：

1. **设计哲学**
   - Academic Intelligence Framework（深蓝 + 编辑式留白）
   - No-Line 规则 —— 用 surface tier 分层代替 1px 边框
2. **令牌**
   - 颜色 / surface 四层 / text 三级 / radius / spacing / elevation
   - 怎么在 SCSS 与 `<style>` 中引用
3. **基础组件**
   - `PageHeader` 使用时机 + slot 说明
   - `SurfaceCard` tier 的选择逻辑
   - `StatTile` 使用场景
   - `EmptyState` 与原 `el-empty` 的选择
4. **与 Element Plus 的协作**
   - 主色通过 CSS 变量继承，**不要**在组件内硬编码颜色
   - 表单首选 `el-form` 不自造
   - 弹窗优先 `el-drawer`（编辑式）> `el-dialog`（阻塞式）
   - 表格 `el-table` 外套 `SurfaceCard no-pad`
   - 按钮主操作用 `type="primary"`，次要用默认 + 无边框
5. **新增页面检查清单**
   - [ ] 外层有 `PageHeader`
   - [ ] 筛选区 `SurfaceCard` 包裹
   - [ ] 表格 `SurfaceCard no-pad` 包裹
   - [ ] 颜色只用 CSS 变量，不写 `#xxx`
   - [ ] 不写 `1px solid`，改用 surface 分层或 elevation
   - [ ] 中文字体在 Noto Sans SC 下渲染 OK
   - [ ] 暗色模式（`html.dark`）测试过
6. **反模式（Do Not）**
   - 禁止在业务页重写 `--el-color-primary`
   - 禁止把 `SurfaceCard` 再塞进 `<el-card>`
   - 禁止在表格行内用大号标题
7. **升级路线**
   - 未来升级 Element Plus 时只需验证令牌兼容，不需要改组件结构

Commit: `docs(web): add UI guidelines for new admin pages`

---

# Stage 4｜收尾

## Task 4.1：构建验证

```bash
cd web && npm run build:prod
```
Expected: 构建成功，无 TS 报错，bundle 大小未失控。

## Task 4.2：手动走查清单

- [ ] Login / Register
- [ ] Dashboard
- [ ] Sidebar 折叠/展开，深色模式
- [ ] Navbar 头像下拉菜单
- [ ] TagsView 切换 / 关闭
- [ ] System 所有 13 个子页面翻一遍
- [ ] Tenant / TenantPackage

## Task 4.3：清理 + 总结 commit

```bash
git commit -m "chore(web): cleanup after stitch redesign"
```

---

# 风险与回滚

| 风险 | 应对 |
|---|---|
| Element Plus 组件在主色变蓝后对比度不足 | `tokens.scss` 里的 `--el-color-primary-light-9` 作为 hover/选中背景保持足够浅 |
| 深色模式下 surface 色阶断裂 | 已在 `tokens.scss` 里专门给 `html.dark` 写一套 |
| `.el-button--primary` 在某些自定义场景被重载 | 搜 `background: #` 与 `color: #` 清查硬编码 |

**回滚**：每 Stage 打 tag（`web-stitch-stage-0` / `-stage-1`...）；任一 Stage 出问题可回到前一 tag。

---

# 工作量估算

| Stage | 子任务 | 估时 |
|---|---|---|
| 0 | 7 任务（令牌/字体/通用/Login/Register/Layout/Settings） | 2 天 |
| 1 | 13 页 Dashboard + 系统 + 日志 | 3-4 天 |
| 2 | 2 页 租户 | 0.5 天 |
| 3 | 规则文档 | 0.5 天 |
| 4 | 构建验证 + 走查 | 0.5 天 |
| **合计** | | **~7 工作日** |

---

# 用户已确认事项

- [x] L2 策略（外壳 + 基础页）
- [x] Element Plus 主色改 `#1A56DB`
- [x] 立即开工
- [x] 分支：`next-kb-webui`（当前）
- [x] 不做业务视图和 ruoyi-surge 模块
- [x] 不依赖 Stitch MCP（复用 user-ui 令牌）
