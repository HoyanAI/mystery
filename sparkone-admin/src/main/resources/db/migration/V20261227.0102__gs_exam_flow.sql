-- 访问员考试流程：题目乱序、材料打开记录、次数重置、考试提醒，以及通识考试的页面菜单

ALTER TABLE gs_exam_paper ADD COLUMN shuffle boolean DEFAULT false NOT NULL;
COMMENT ON COLUMN gs_exam_paper.shuffle IS '是否打乱题目顺序，每次考试各不相同';
ALTER TABLE gs_exam_paper_version ADD COLUMN shuffle boolean DEFAULT false NOT NULL;
COMMENT ON COLUMN gs_exam_paper_version.shuffle IS '是否打乱题目顺序';
ALTER TABLE gs_exam_attempt ADD COLUMN voided boolean DEFAULT false NOT NULL;
COMMENT ON COLUMN gs_exam_attempt.voided IS '后台重置次数后为 true：记录保留，但不再计入已考次数';

CREATE TABLE gs_exam_material_view (
    id bigint NOT NULL,
    visitor_id bigint NOT NULL,
    material_id bigint NOT NULL,
    view_time timestamp without time zone NOT NULL,
    tenant_id   character varying(20)  DEFAULT '000000'::character varying,
    create_dept bigint,
    create_by   bigint,
    create_time timestamp without time zone,
    update_by   bigint,
    update_time timestamp without time zone,
    CONSTRAINT pk_gs_exam_material_view PRIMARY KEY (id)
);
CREATE UNIQUE INDEX uk_gs_exam_material_view ON gs_exam_material_view (tenant_id, visitor_id, material_id);
COMMENT ON TABLE gs_exam_material_view IS '神访培训材料打开记录（交叉数据）。每份材料打开过才能开考';
COMMENT ON COLUMN gs_exam_material_view.id IS '主键';
COMMENT ON COLUMN gs_exam_material_view.visitor_id IS '访问员编号';
COMMENT ON COLUMN gs_exam_material_view.material_id IS '材料编号';
COMMENT ON COLUMN gs_exam_material_view.view_time IS '首次打开时间';
COMMENT ON COLUMN gs_exam_material_view.tenant_id IS '租户编号';
COMMENT ON COLUMN gs_exam_material_view.create_dept IS '创建部门';
COMMENT ON COLUMN gs_exam_material_view.create_by IS '创建人';
COMMENT ON COLUMN gs_exam_material_view.create_time IS '创建时间';
COMMENT ON COLUMN gs_exam_material_view.update_by IS '更新人';
COMMENT ON COLUMN gs_exam_material_view.update_time IS '更新时间';

-- 免考与考试记录按版本、按轮次查
CREATE INDEX idx_gs_exam_attempt_version ON gs_exam_attempt (tenant_id, version_id, visitor_id);
CREATE INDEX idx_gs_exam_attempt_round ON gs_exam_attempt (tenant_id, round_id);

COMMENT ON COLUMN gs_task_reminder.kind IS '提醒类型：hours 小时提醒，days 天数提醒；exam_hours、exam_days 为待考试的同类提醒';
COMMENT ON COLUMN gs_task_reminder.ready_time IS '发送时任务的计时起点，考试提醒为确认承接的时间';
COMMENT ON COLUMN gs_admission.source IS '来源：manual 手工标记，exam 考试通过或免考';

-- 菜单：项目考试的次数重置；通识考试页面
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (23028, '考试次数重置', 23020, 8, '', '', '', '1', '0', 'F', '0', '0', 'gs:exam:reset', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (20060, '通识考试', 20000, 3, 'examGlobal', 'gs/examGlobal/index', '', '1', '0', 'C', '0', '0', 'gs:examGlobal:list', 'documentation', 103, 1, now(), NULL, NULL, '访问员注册后的通识考试') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (20061, '通识考试维护', 20060, 1, '', '', '', '1', '0', 'F', '0', '0', 'gs:examGlobal:edit', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (20062, '通识考试发布', 20060, 2, '', '', '', '1', '0', 'F', '0', '0', 'gs:examGlobal:publish', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (20063, '通识考试次数重置', 20060, 3, '', '', '', '1', '0', 'F', '0', '0', 'gs:examGlobal:reset', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
