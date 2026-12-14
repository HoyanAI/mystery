-- 神访 B10：评分、审核流转与放行
-- 依据：docs/plans/2026-12-13-神访整体开发规划.md 第 8 节 B10

-- 作答层：AI 判定状态与说明
ALTER TABLE gs_answer_item ADD COLUMN judge_status character varying(10);
ALTER TABLE gs_answer_item ADD COLUMN comment character varying(500);
ALTER TABLE gs_answer_item ADD COLUMN judge_attempts integer DEFAULT 0 NOT NULL;
COMMENT ON COLUMN gs_answer_item.judge_status IS 'AI 层判定状态：ok 成功，failed 失败（转 CK），pending 待判定';
COMMENT ON COLUMN gs_answer_item.comment IS '判定说明（AI 或 CK）';
COMMENT ON COLUMN gs_answer_item.judge_attempts IS 'AI 判定已尝试次数（超过 3 次记为 failed）';
-- 重试扫描：按状态与更新时间找出长时间仍为 pending 的 AI 项
CREATE INDEX idx_gs_answer_item_pending ON gs_answer_item (judge_status, update_time) WHERE judge_status = 'pending';

-- 任务：QC 抽样与放行时间
ALTER TABLE gs_task ADD COLUMN qc_sampled boolean DEFAULT false NOT NULL;
ALTER TABLE gs_task ADD COLUMN released_time timestamp without time zone;
COMMENT ON COLUMN gs_task.qc_sampled IS '是否被 QC 抽中（进入 QC 步骤时按抽样比例确定）';
COMMENT ON COLUMN gs_task.released_time IS '放行时间';
CREATE INDEX idx_gs_task_review ON gs_task (tenant_id, status, round_id);

-- 报告版本（租户级，只插入不修改）
CREATE TABLE gs_report_version (
    report_id       bigint                 NOT NULL,
    task_id         bigint                 NOT NULL,
    version_no      integer                NOT NULL,
    source          character varying(20)  DEFAULT 'release'::character varying NOT NULL,
    version_id      bigint                 NOT NULL,
    answers         jsonb                  NOT NULL,
    question_scores jsonb                  NOT NULL,
    module_scores   jsonb                  NOT NULL,
    skipped         jsonb                  NOT NULL,
    total           numeric(7,2),
    score_mode      character varying(20)  NOT NULL,
    created_by      bigint,
    tenant_id   character varying(20)  DEFAULT '000000'::character varying,
    create_dept bigint,
    create_by   bigint,
    create_time timestamp without time zone,
    update_by   bigint,
    update_time timestamp without time zone,
    CONSTRAINT pk_gs_report_version PRIMARY KEY (report_id)
);
-- 重复放行不会重复生成
CREATE UNIQUE INDEX uk_gs_report_version ON gs_report_version (tenant_id, task_id, version_no);
COMMENT ON TABLE gs_report_version IS '神访报告版本（只插入不修改）';
COMMENT ON COLUMN gs_report_version.report_id IS '报告版本编号';
COMMENT ON COLUMN gs_report_version.task_id IS '任务编号';
COMMENT ON COLUMN gs_report_version.version_no IS '版本号，从 1 起';
COMMENT ON COLUMN gs_report_version.source IS '来源：release 放行，appeal 申诉改分';
COMMENT ON COLUMN gs_report_version.version_id IS '问卷版本';
COMMENT ON COLUMN gs_report_version.answers IS '每题最终值与来源层';
COMMENT ON COLUMN gs_report_version.question_scores IS '每题得分';
COMMENT ON COLUMN gs_report_version.module_scores IS '模块分';
COMMENT ON COLUMN gs_report_version.skipped IS '被跳过的题';
COMMENT ON COLUMN gs_report_version.total IS '总分';
COMMENT ON COLUMN gs_report_version.score_mode IS '计分模式：pass_rate、weighted';
COMMENT ON COLUMN gs_report_version.created_by IS '生成人';
COMMENT ON COLUMN gs_report_version.tenant_id IS '租户编号';
COMMENT ON COLUMN gs_report_version.create_dept IS '创建部门';
COMMENT ON COLUMN gs_report_version.create_by IS '创建者';
COMMENT ON COLUMN gs_report_version.create_time IS '创建时间';
COMMENT ON COLUMN gs_report_version.update_by IS '更新者';
COMMENT ON COLUMN gs_report_version.update_time IS '更新时间';

-- 结算条目（交叉数据：带租户与访问员）
CREATE TABLE gs_settlement_item (
    item_id     bigint                 NOT NULL,
    task_id     bigint                 NOT NULL,
    visitor_id  bigint                 NOT NULL,
    round_id    bigint                 NOT NULL,
    amount      numeric(10,2)          NOT NULL,
    status      character varying(20)  DEFAULT 'pending'::character varying NOT NULL,
    tenant_id   character varying(20)  DEFAULT '000000'::character varying,
    create_dept bigint,
    create_by   bigint,
    create_time timestamp without time zone,
    update_by   bigint,
    update_time timestamp without time zone,
    CONSTRAINT pk_gs_settlement_item PRIMARY KEY (item_id)
);
-- 重复放行不会重复生成
CREATE UNIQUE INDEX uk_gs_settlement_item ON gs_settlement_item (tenant_id, task_id);
CREATE INDEX idx_gs_settlement_item_visitor ON gs_settlement_item (visitor_id, status);
COMMENT ON TABLE gs_settlement_item IS '神访结算条目（交叉数据：带租户与访问员）';
COMMENT ON COLUMN gs_settlement_item.item_id IS '结算条目编号';
COMMENT ON COLUMN gs_settlement_item.task_id IS '任务编号';
COMMENT ON COLUMN gs_settlement_item.visitor_id IS '访问员编号';
COMMENT ON COLUMN gs_settlement_item.round_id IS '轮次编号';
COMMENT ON COLUMN gs_settlement_item.amount IS '金额（放行时的最终单价）';
COMMENT ON COLUMN gs_settlement_item.status IS '状态：pending 待结算';
COMMENT ON COLUMN gs_settlement_item.tenant_id IS '租户编号';
COMMENT ON COLUMN gs_settlement_item.create_dept IS '创建部门';
COMMENT ON COLUMN gs_settlement_item.create_by IS '创建者';
COMMENT ON COLUMN gs_settlement_item.create_time IS '创建时间';
COMMENT ON COLUMN gs_settlement_item.update_by IS '更新者';
COMMENT ON COLUMN gs_settlement_item.update_time IS '更新时间';

-- 菜单：25000 目录“审核”；25020 审核工作台；25040 QC 放行。不放进任何租户套餐，上线时另行更新套餐
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (25000, '审核', 0, 25, 'gs-review', NULL, '', '1', '0', 'M', '0', '0', '', 'checkbox', 103, 1, now(), NULL, NULL, '神访审核目录') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (25020, '审核工作台', 25000, 1, 'workbench', 'gs/review/index', '', '1', '0', 'C', '0', '0', 'gs:review:list', 'edit', 103, 1, now(), NULL, NULL, '审核工作台菜单') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (25021, '审核列表', 25020, 1, '', '', '', '1', '0', 'F', '0', '0', 'gs:review:list', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (25022, '审核详情', 25020, 2, '', '', '', '1', '0', 'F', '0', '0', 'gs:review:query', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (25023, '保存判定', 25020, 3, '', '', '', '1', '0', 'F', '0', '0', 'gs:review:judge', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (25024, '审核通过', 25020, 4, '', '', '', '1', '0', 'F', '0', '0', 'gs:review:pass', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (25025, '审核退回', 25020, 5, '', '', '', '1', '0', 'F', '0', '0', 'gs:review:return', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (25026, '放行', 25020, 6, '', '', '', '1', '0', 'F', '0', '0', 'gs:review:release', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (25040, 'QC 放行', 25000, 2, 'qc', 'gs/review/qc', '', '1', '0', 'C', '0', '0', 'gs:review:list', 'guide', 103, 1, now(), NULL, NULL, 'QC 放行菜单') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (25041, 'QC 列表', 25040, 1, '', '', '', '1', '0', 'F', '0', '0', 'gs:review:list', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (25042, 'QC 详情', 25040, 2, '', '', '', '1', '0', 'F', '0', '0', 'gs:review:query', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (25043, 'QC 放行', 25040, 3, '', '', '', '1', '0', 'F', '0', '0', 'gs:review:release', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
