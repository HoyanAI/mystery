-- 切换租户视角的按钮权限（06 账号与租户方案 2.1）
-- 默认租户下持有该权限的内部员工，可以通过 X-Tenant-Dynamic 请求头切换到品牌租户查看数据。
-- 挂在根节点下：按钮不生成路由，也不会把上级目录带进员工的侧边栏。不放进任何租户套餐。
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark)
VALUES (2104, '切换租户视角', 0, 90, '#', '', '', '1', '0', 'F', '0', '0', 'system:tenant:switch', '#', 103, 1, now(), NULL, NULL, '内部员工跨租户工作')
ON CONFLICT (menu_id) DO NOTHING;
