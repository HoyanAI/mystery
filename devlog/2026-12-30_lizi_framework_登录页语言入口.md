# 2026-12-30 | 管理后台 | 登录页隐藏语言入口

- 作者：栗子
- 模块：后台登录
- 影响路径：`web/src/settings.ts`、`web/src/views/login.vue`、`web/src/views/tenant/root/login.vue`
- 关键词：切换语言、LangSelect、登录页、租户
- 取代：[后台入口隐藏](2026-12-30_lizi_framework_后台入口隐藏.md)中保留登录页语言按钮的约定。其他入口沿用原约定。

## 显示范围

- 用户补充要求登录前也隐藏切换语言。默认登录模板和租户登录模板共用 `showLoginLanguageSwitch`，恢复时将它设为 `true`。
- 隐藏时连同按钮外层一起收起，避免在表单上方保留空行。注册页仍使用原有的语言选择组件。

## 回归检查

- 两套模板都应隐藏按钮，并继续按已选语言展示表单和必填提示。对应测试见 `web/src/views/__tests__/login-language.spec.ts`。
