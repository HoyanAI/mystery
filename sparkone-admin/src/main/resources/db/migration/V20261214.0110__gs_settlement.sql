-- 神访 B14：结算、工资表批次、轮次完结时间、附件清理时间
-- 依据：docs/plans/2026-12-13-神访整体开发规划.md 第 8 节 B14

-- 结算条目：增加类型、批次、出表时间、补偿原因（create_by、update_time 在 B10 建表时已有）
ALTER TABLE gs_settlement_item ADD COLUMN kind character varying(20) DEFAULT 'task'::character varying NOT NULL;
ALTER TABLE gs_settlement_item ADD COLUMN batch_id bigint;
ALTER TABLE gs_settlement_item ADD COLUMN exported_time timestamp without time zone;
ALTER TABLE gs_settlement_item ADD COLUMN reason character varying(200);
COMMENT ON COLUMN gs_settlement_item.kind IS '类型：task 任务结算、compensation 手工补偿';
COMMENT ON COLUMN gs_settlement_item.batch_id IS '工资表批次编号';
COMMENT ON COLUMN gs_settlement_item.exported_time IS '出表时间';
COMMENT ON COLUMN gs_settlement_item.reason IS '补偿原因';
COMMENT ON COLUMN gs_settlement_item.status IS '状态：pending 待结算、exported 已出表';

-- 重复放行不会重复生成：只约束任务结算条目，补偿条目可以有多条
DROP INDEX uk_gs_settlement_item;
CREATE UNIQUE INDEX uk_gs_settlement_item ON gs_settlement_item (tenant_id, task_id) WHERE kind = 'task';
CREATE INDEX idx_gs_settlement_item_batch ON gs_settlement_item (batch_id);
CREATE INDEX idx_gs_settlement_item_status ON gs_settlement_item (tenant_id, status, round_id);

-- 工资表批次（租户级）
CREATE TABLE gs_settlement_batch (
    batch_id      bigint                 NOT NULL,
    batch_no      character varying(30)  NOT NULL,
    round_id      bigint,
    item_count    integer                DEFAULT 0 NOT NULL,
    visitor_count integer                DEFAULT 0 NOT NULL,
    total_amount  numeric(12,2)          DEFAULT 0 NOT NULL,
    remark        character varying(200),
    tenant_id     character varying(20)  DEFAULT '000000'::character varying,
    create_dept   bigint,
    create_by     bigint,
    create_time   timestamp without time zone,
    update_by     bigint,
    update_time   timestamp without time zone,
    CONSTRAINT pk_gs_settlement_batch PRIMARY KEY (batch_id)
);
CREATE UNIQUE INDEX uk_gs_settlement_batch_no ON gs_settlement_batch (tenant_id, batch_no);
COMMENT ON TABLE gs_settlement_batch IS '神访工资表批次（租户级）';
COMMENT ON COLUMN gs_settlement_batch.batch_id IS '批次编号';
COMMENT ON COLUMN gs_settlement_batch.batch_no IS '批次号：yyyyMMdd-序号，租户内唯一';
COMMENT ON COLUMN gs_settlement_batch.round_id IS '轮次编号（按轮次生成时有值）';
COMMENT ON COLUMN gs_settlement_batch.item_count IS '条目数';
COMMENT ON COLUMN gs_settlement_batch.visitor_count IS '访问员数';
COMMENT ON COLUMN gs_settlement_batch.total_amount IS '合计金额';
COMMENT ON COLUMN gs_settlement_batch.remark IS '备注';
COMMENT ON COLUMN gs_settlement_batch.tenant_id IS '租户编号';
COMMENT ON COLUMN gs_settlement_batch.create_dept IS '创建部门';
COMMENT ON COLUMN gs_settlement_batch.create_by IS '创建者';
COMMENT ON COLUMN gs_settlement_batch.create_time IS '创建时间';
COMMENT ON COLUMN gs_settlement_batch.update_by IS '更新者';
COMMENT ON COLUMN gs_settlement_batch.update_time IS '更新时间';

-- 轮次完结时间
ALTER TABLE gs_round ADD COLUMN finished_time timestamp without time zone;
COMMENT ON COLUMN gs_round.finished_time IS '完结时间';

-- 附件与口述录音的清理时间
ALTER TABLE gs_attachment ADD COLUMN cleared_time timestamp without time zone;
COMMENT ON COLUMN gs_attachment.cleared_time IS '清理时间';
ALTER TABLE gs_dictation ADD COLUMN cleared_time timestamp without time zone;
COMMENT ON COLUMN gs_dictation.cleared_time IS '清理时间';
COMMENT ON COLUMN gs_dictation.status IS '状态：transcribing 转写中、done 完成、failed 失败、cleared 已清理';

-- 菜单：27000 目录“结算”；27020 结算条目；27040 工资表批次。不放进任何租户套餐，上线时另行更新套餐
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (27000, '结算', 0, 27, 'gs-settlement', NULL, '', '1', '0', 'M', '0', '0', '', 'money', 103, 1, now(), NULL, NULL, '神访结算目录') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (27020, '结算条目', 27000, 1, 'item', 'gs/settlement/index', '', '1', '0', 'C', '0', '0', 'gs:settlement:list', 'list', 103, 1, now(), NULL, NULL, '结算条目菜单') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (27021, '条目查询', 27020, 1, '', '', '', '1', '0', 'F', '0', '0', 'gs:settlement:list', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (27022, '新增补偿', 27020, 2, '', '', '', '1', '0', 'F', '0', '0', 'gs:settlement:add', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (27023, '删除补偿', 27020, 3, '', '', '', '1', '0', 'F', '0', '0', 'gs:settlement:remove', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (27024, '生成工资表', 27020, 4, '', '', '', '1', '0', 'F', '0', '0', 'gs:settlement:export', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (27040, '工资表批次', 27000, 2, 'batch', 'gs/settlement/batch', '', '1', '0', 'C', '0', '0', 'gs:settlement:list', 'excel', 103, 1, now(), NULL, NULL, '工资表批次菜单') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (27041, '批次查询', 27040, 1, '', '', '', '1', '0', 'F', '0', '0', 'gs:settlement:list', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (27042, '下载工资表', 27040, 2, '', '', '', '1', '0', 'F', '0', '0', 'gs:settlement:export', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
