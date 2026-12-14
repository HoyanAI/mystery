-- 神访 B13：申诉（工单、报告版本关联、菜单与客户角色）
-- 依据：docs/plans/2026-12-13-神访整体开发规划.md 第 8 节 B13

CREATE TABLE gs_appeal (
    appeal_id         bigint                  NOT NULL,
    task_id           bigint                  NOT NULL,
    round_id          bigint,
    store_id          bigint,
    store_code        character varying(64),
    store_name        character varying(100),
    report_version_no integer                 NOT NULL,
    content           character varying(2000) NOT NULL,
    status            character varying(20)   DEFAULT 'submitted'::character varying NOT NULL,
    submitter         bigint                  NOT NULL,
    submit_time       timestamp without time zone NOT NULL,
    ops_note          character varying(500),
    ops_by            bigint,
    ops_time          timestamp without time zone,
    decision_note     character varying(500),
    decided_by        bigint,
    decided_time      timestamp without time zone,
    new_version_no    integer,
    close_reason      character varying(500),
    closed_by         bigint,
    closed_time       timestamp without time zone,
    tenant_id   character varying(20)  DEFAULT '000000'::character varying,
    create_dept bigint,
    create_by   bigint,
    create_time timestamp without time zone,
    update_by   bigint,
    update_time timestamp without time zone,
    CONSTRAINT pk_gs_appeal PRIMARY KEY (appeal_id)
);
-- 同一份报告（任务）同时只允许一个未关闭的申诉，并发提交由它兜底
CREATE UNIQUE INDEX uk_gs_appeal_open ON gs_appeal (tenant_id, task_id) WHERE status <> 'closed';
CREATE INDEX idx_gs_appeal_status ON gs_appeal (tenant_id, status, submit_time);
CREATE INDEX idx_gs_appeal_store ON gs_appeal (tenant_id, store_id);
COMMENT ON TABLE gs_appeal IS '神访申诉工单（租户级）';
COMMENT ON COLUMN gs_appeal.appeal_id IS '申诉编号';
COMMENT ON COLUMN gs_appeal.task_id IS '任务编号（申诉对象是该任务的报告）';
COMMENT ON COLUMN gs_appeal.round_id IS '轮次编号';
COMMENT ON COLUMN gs_appeal.store_id IS '门店编号';
COMMENT ON COLUMN gs_appeal.store_code IS '门店编码快照';
COMMENT ON COLUMN gs_appeal.store_name IS '门店名称快照';
COMMENT ON COLUMN gs_appeal.report_version_no IS '发起时的报告版本号';
COMMENT ON COLUMN gs_appeal.content IS '申诉内容';
COMMENT ON COLUMN gs_appeal.status IS '状态：submitted 已提交，ops_checking 营运核查中，pending_am 待 AM 裁定，rejected 已驳回，adjusted 已改分，closed 已关闭';
COMMENT ON COLUMN gs_appeal.submitter IS '发起人（客户账号）';
COMMENT ON COLUMN gs_appeal.submit_time IS '提交时间';
COMMENT ON COLUMN gs_appeal.ops_note IS '营运核查备注';
COMMENT ON COLUMN gs_appeal.ops_by IS '营运核查人';
COMMENT ON COLUMN gs_appeal.ops_time IS '核查完成时间';
COMMENT ON COLUMN gs_appeal.decision_note IS '裁定说明（对客户可见）';
COMMENT ON COLUMN gs_appeal.decided_by IS '裁定人';
COMMENT ON COLUMN gs_appeal.decided_time IS '裁定时间';
COMMENT ON COLUMN gs_appeal.new_version_no IS '改分生成的报告版本号';
COMMENT ON COLUMN gs_appeal.close_reason IS '关闭原因';
COMMENT ON COLUMN gs_appeal.closed_by IS '关闭人';
COMMENT ON COLUMN gs_appeal.closed_time IS '关闭时间';
COMMENT ON COLUMN gs_appeal.tenant_id IS '租户编号';
COMMENT ON COLUMN gs_appeal.create_dept IS '创建部门';
COMMENT ON COLUMN gs_appeal.create_by IS '创建者';
COMMENT ON COLUMN gs_appeal.create_time IS '创建时间';
COMMENT ON COLUMN gs_appeal.update_by IS '更新者';
COMMENT ON COLUMN gs_appeal.update_time IS '更新时间';

-- 报告版本记录产生它的申诉
ALTER TABLE gs_report_version ADD COLUMN appeal_id bigint;
COMMENT ON COLUMN gs_report_version.appeal_id IS '申诉改分产生的版本对应的申诉编号，放行版本为空';

-- 菜单：客户门户下的“申诉”（26060 页面，按钮 26061 到 26065）
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (26060, '申诉', 26000, 4, 'appeal', 'gs/appeal/index', '', '1', '0', 'C', '0', '0', 'gs:appeal:list', 'message', 103, 1, now(), NULL, NULL, '申诉菜单') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (26061, '申诉查询', 26060, 1, '', '', '', '1', '0', 'F', '0', '0', 'gs:appeal:query', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (26062, '发起申诉', 26060, 2, '', '', '', '1', '0', 'F', '0', '0', 'gs:appeal:submit', '#', 103, 1, now(), NULL, NULL, '发起、撤回、确认结案（客户）') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (26063, '申诉核查', 26060, 3, '', '', '', '1', '0', 'F', '0', '0', 'gs:appeal:check', '#', 103, 1, now(), NULL, NULL, '受理与核查完成（员工）') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (26064, '申诉裁定', 26060, 4, '', '', '', '1', '0', 'F', '0', '0', 'gs:appeal:decide', '#', 103, 1, now(), NULL, NULL, '驳回、改分与预览（员工）') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (26065, '申诉关闭', 26060, 5, '', '', '', '1', '0', 'F', '0', '0', 'gs:appeal:close', '#', 103, 1, now(), NULL, NULL, '员工直接关闭') ON CONFLICT (menu_id) DO NOTHING;

-- 已有租户的客户角色补上申诉菜单（页面、查询、发起）；核查、裁定、关闭只给员工，不赋给客户角色。
-- sys_role 带租户列，这里按角色键跨租户补，不依赖当前租户上下文
INSERT INTO public.sys_role_menu (role_id, menu_id)
SELECT r.role_id, m.menu_id
FROM public.sys_role r
CROSS JOIN (VALUES (26060), (26061), (26062)) AS m(menu_id)
WHERE r.role_key = 'gs_customer' AND r.del_flag = '0'
ON CONFLICT (role_id, menu_id) DO NOTHING;
