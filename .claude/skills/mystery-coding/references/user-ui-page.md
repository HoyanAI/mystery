# 移动端页面（user-ui）

技术栈：Vue 3、TypeScript、Vant 4、Pinia、Vite。包管理器只用 npm。运行在手机浏览器和微信内置浏览器里。

目前只有登录、首页占位、个人中心三个页面。神访的访问员端在这里建。

`user-ui` 是**访问员端**：登录的是访问员（`/auth/login`，授权类型 `visitor_password`、`visitor_sms`，访问员客户端的 clientId 见 `.env.*`），不属于任何租户，不带 `X-Tenant-Code`，不显示租户品牌。访问员只能调 `/gs/m/**` 和 `/auth/**`，调其他接口返回 403。

## 参照文件

| 内容 | 文件（都在 `user-ui/src/` 下） |
|---|---|
| 接口定义 | `api/auth.ts` |
| 页面 | `pages/login/index.vue`、`pages/register/index.vue`、`pages/profile/index.vue`、`pages/home/index.vue` |
| 请求封装 | `utils/request.ts` |
| 路由与登录守卫 | `router/index.ts` |
| 登录态 | `stores/auth.ts`；短信倒计时 `composables/useSmsCode.ts`；格式校验 `utils/validate.ts` |
| 布局 | `components/layout/` 下的 `AppShell.vue`、`MobileLayout.vue`、`MobileTabBar.vue` |
| 公共组件 | `components/common/` 下的 `SurfaceCard.vue`、`SectionHeader.vue`、`AppCard.vue`、`StatTile.vue` |
| 设计令牌 | `styles/tokens.css` |

## 与后台前端的区别

这两个前端的写法不同，不要互相照搬。

| 项 | 后台 `web/` | 移动端 `user-ui/` |
|---|---|---|
| 包管理器 | pnpm | npm |
| 组件库 | Element Plus | Vant |
| 路由 | 后端按菜单下发 | 前端 `router/index.ts` 里写死 |
| 接口定义 | 每个资源一个目录，`index.ts` 加 `types.ts` | 每个领域一个文件，类型写在同一个文件里 |
| 页面目录 | `src/views/` | `src/pages/` |
| 代码风格 | 有分号 | 无分号 |
| 权限 | 菜单和按钮权限码 | 只有登录与否，路由的 `meta.noAuth` 标记免登录页面 |

## 页面写法

- `<script setup lang="ts">`。Vant 组件自动导入，直接在模板里用 `van-` 开头的标签。
- 新页面在 `router/index.ts` 里登记，带 `meta.title`。不需要登录的页面加 `meta.noAuth: true`。
- 页面放进布局里显示。需要出现在底部导航的，改 `MobileTabBar.vue`。
- 发请求一律用 `@/utils/request`。它会加客户端标识、登录令牌，本地开发时自动加租户代码请求头。
- 提示用 Vant 的 `showToast` 等函数。

## 样式必须用设计令牌

`npm run check:ui` 会检查所有页面的样式，写死的色值会报错。

- 颜色、字号、间距、圆角、阴影都用 `styles/tokens.css` 里的变量，例如 `var(--space-5)`。
- 确实不适用的行，在行尾加注释 `ui-token-ok` 并写明原因。
- 卡片、分节标题用公共组件，不要自己重画。
- 页面要同时适配手机和较宽的屏幕，断点写法照 `pages/home/index.vue`。需要在脚本里判断屏幕宽度时用 `composables/useBreakpoint.ts`。

## 访问员端的特殊约束

实现前先读 `docs/mystery/02-实体与闭环梳理.md` 第 4 节和 `docs/mystery/05-问卷模块方案_form-create.md`。

- 访问员不是后台用户，后端接口一律放在 `/gs/m/**`，服务层用 `VisitorScope` 取本人编号、查交叉数据（跨租户但只查本人）。方案见 `docs/mystery/06-账号与租户方案.md`。
- 问卷题目的渲染用 form-create 的移动端渲染器，一个模块一页。
- 每题作答后立即保存；断网时先存在手机本地，联网后补传。
- 大附件用自研的上传组件，支持分片和续传，不用 Vant 自带的上传组件。
- 对访问员隐藏的题目由服务端在下发前删除，前端不做这个判断。
- 微信内置浏览器的兼容性要在真机上验证，不能只看电脑浏览器的手机模拟。

## 校验

`script/ci/ci.sh user-ui`（安装、类型检查、构建、依赖审计），改了样式另跑 `npm run check:ui`。新增依赖后要提交 `package-lock.json`。
