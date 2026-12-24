// 侧栏按路由识别目录，授权树接口只提供菜单编号。两处共用同一套分组和名称。
export const projectMenu = {
  directories: [
    { id: '23000', path: '/gs-questionnaire' },
    { id: '24000', path: '/gs-round' }
  ],
  title: '项目',
  config: { id: '24060', path: '/gs-round/config', title: '品牌执行配置' }
};
