-- 神访 B12：报告与客户端（合格线、上传的报告、客户门户报告菜单）
-- 依据：docs/plans/2026-12-13-神访整体开发规划.md 第 8 节 B12

-- 合格线：随配置快照生效，已有租户默认 80
ALTER TABLE gs_tenant_config ADD COLUMN pass_line numeric(5,2) DEFAULT 80 NOT NULL;
COMMENT ON COLUMN gs_tenant_config.pass_line IS '合格线（0 到 100），报告通过率与是否合格按它判断';

-- 上传的报告（租户级，挂在单店任务上）
CREATE TABLE gs_report_file (
    file_id         bigint                 NOT NULL,
    task_id         bigint                 NOT NULL,
    title           character varying(200) NOT NULL,
    status          character varying(20)  DEFAULT 'draft'::character varying NOT NULL,
    current_version integer                DEFAULT 0 NOT NULL,
    published_time  timestamp without time zone,
    tenant_id   character varying(20)  DEFAULT '000000'::character varying,
    create_dept bigint,
    create_by   bigint,
    create_time timestamp without time zone,
    update_by   bigint,
    update_time timestamp without time zone,
    CONSTRAINT pk_gs_report_file PRIMARY KEY (file_id)
);
CREATE INDEX idx_gs_report_file_task ON gs_report_file (tenant_id, task_id, status);
COMMENT ON TABLE gs_report_file IS '神访上传的报告（租户级）';
COMMENT ON COLUMN gs_report_file.file_id IS '报告文件编号';
COMMENT ON COLUMN gs_report_file.task_id IS '任务编号';
COMMENT ON COLUMN gs_report_file.title IS '标题';
COMMENT ON COLUMN gs_report_file.status IS '状态：draft 草稿，published 已发布，withdrawn 已撤下';
COMMENT ON COLUMN gs_report_file.current_version IS '当前（最新）版本号';
COMMENT ON COLUMN gs_report_file.published_time IS '最近发布时间';
COMMENT ON COLUMN gs_report_file.tenant_id IS '租户编号';
COMMENT ON COLUMN gs_report_file.create_dept IS '创建部门';
COMMENT ON COLUMN gs_report_file.create_by IS '创建者';
COMMENT ON COLUMN gs_report_file.create_time IS '创建时间';
COMMENT ON COLUMN gs_report_file.update_by IS '更新者';
COMMENT ON COLUMN gs_report_file.update_time IS '更新时间';

-- 上传报告的版本（只插入，旧版本留存）
CREATE TABLE gs_report_file_version (
    id           bigint                 NOT NULL,
    file_id      bigint                 NOT NULL,
    version_no   integer                NOT NULL,
    object_key   character varying(500) NOT NULL,
    store        character varying(10)  NOT NULL,
    file_name    character varying(255) NOT NULL,
    content_type character varying(100) NOT NULL,
    file_size    bigint                 NOT NULL,
    tenant_id   character varying(20)  DEFAULT '000000'::character varying,
    create_dept bigint,
    create_by   bigint,
    create_time timestamp without time zone,
    update_by   bigint,
    update_time timestamp without time zone,
    CONSTRAINT pk_gs_report_file_version PRIMARY KEY (id)
);
CREATE UNIQUE INDEX uk_gs_report_file_version ON gs_report_file_version (tenant_id, file_id, version_no);
COMMENT ON TABLE gs_report_file_version IS '神访上传报告的版本（租户级，只插入）';
COMMENT ON COLUMN gs_report_file_version.id IS '版本记录编号';
COMMENT ON COLUMN gs_report_file_version.file_id IS '报告文件编号';
COMMENT ON COLUMN gs_report_file_version.version_no IS '版本号，从 1 起';
COMMENT ON COLUMN gs_report_file_version.object_key IS '对象键';
COMMENT ON COLUMN gs_report_file_version.store IS '存储：s3、local';
COMMENT ON COLUMN gs_report_file_version.file_name IS '原始文件名（仅展示）';
COMMENT ON COLUMN gs_report_file_version.content_type IS '内容类型（按扩展名规范化）';
COMMENT ON COLUMN gs_report_file_version.file_size IS '文件大小（字节）';
COMMENT ON COLUMN gs_report_file_version.tenant_id IS '租户编号';
COMMENT ON COLUMN gs_report_file_version.create_dept IS '创建部门';
COMMENT ON COLUMN gs_report_file_version.create_by IS '创建者（上传人）';
COMMENT ON COLUMN gs_report_file_version.create_time IS '创建时间（上传时间）';
COMMENT ON COLUMN gs_report_file_version.update_by IS '更新者';
COMMENT ON COLUMN gs_report_file_version.update_time IS '更新时间';

-- 菜单：客户门户下的“门店报告”“全国汇总”（26000 段）。
-- 26020 页面下的 26023 到 26025 是员工管理上传报告的按钮，不赋给客户角色
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (26020, '门店报告', 26000, 2, 'report', 'gs/report/index', '', '1', '0', 'C', '0', '0', 'gs:report:list', 'documentation', 103, 1, now(), NULL, NULL, '门店报告菜单') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (26021, '报告查询', 26020, 1, '', '', '', '1', '0', 'F', '0', '0', 'gs:report:query', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (26022, '报告导出', 26020, 2, '', '', '', '1', '0', 'F', '0', '0', 'gs:report:export', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (26023, '上传报告查看', 26020, 3, '', '', '', '1', '0', 'F', '0', '0', 'gs:reportFile:list', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (26024, '上传报告上传', 26020, 4, '', '', '', '1', '0', 'F', '0', '0', 'gs:reportFile:upload', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (26025, '上传报告发布', 26020, 5, '', '', '', '1', '0', 'F', '0', '0', 'gs:reportFile:publish', '#', 103, 1, now(), NULL, NULL, '发布与撤下') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (26040, '全国汇总', 26000, 3, 'summary', 'gs/report/summary', '', '1', '0', 'C', '0', '0', 'gs:report:list', 'chart', 103, 1, now(), NULL, NULL, '全国汇总菜单') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (26041, '汇总导出', 26040, 1, '', '', '', '1', '0', 'F', '0', '0', 'gs:report:export', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;

-- 已有租户的客户角色补上报告菜单（新建的客户角色由应用代码关联同一批菜单）。
-- sys_role 带租户列，这里按角色键跨租户补，不依赖当前租户上下文
INSERT INTO public.sys_role_menu (role_id, menu_id)
SELECT r.role_id, m.menu_id
FROM public.sys_role r
CROSS JOIN (VALUES (26020), (26021), (26022), (26040), (26041)) AS m(menu_id)
WHERE r.role_key = 'gs_customer' AND r.del_flag = '0'
ON CONFLICT (role_id, menu_id) DO NOTHING;
