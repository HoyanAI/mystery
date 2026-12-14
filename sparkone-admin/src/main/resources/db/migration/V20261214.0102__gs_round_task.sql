-- 神访 B7：租户配置、轮次、当轮名单、单店任务、调价、审计日志与后台菜单
-- 依据：docs/plans/2026-12-13-神访整体开发规划.md 第 8 节 B7

CREATE TABLE gs_tenant_config (
    config_id             bigint                NOT NULL,
    audit_steps           jsonb                 NOT NULL,
    reminder_hours_enabled boolean              DEFAULT true NOT NULL,
    reminder_hours        integer               DEFAULT 72 NOT NULL,
    reminder_days_enabled boolean               DEFAULT true NOT NULL,
    reminder_days         integer               DEFAULT 7 NOT NULL,
    qc_sample_rate        integer               DEFAULT 20 NOT NULL,
    price_approval_ratio  numeric(7,2)          DEFAULT 30 NOT NULL,
    repeat_limit_months   integer               DEFAULT 6 NOT NULL,
    appeal_window_days    integer               DEFAULT 7 NOT NULL,
    tenant_id   character varying(20)  DEFAULT '000000'::character varying,
    create_dept bigint,
    create_by   bigint,
    create_time timestamp without time zone,
    update_by   bigint,
    update_time timestamp without time zone,
    CONSTRAINT pk_gs_tenant_config PRIMARY KEY (config_id)
);
CREATE UNIQUE INDEX uk_gs_tenant_config_tenant ON gs_tenant_config (tenant_id);
COMMENT ON TABLE gs_tenant_config IS '神访租户配置（租户级，每个租户一行，没有记录时按默认值）';
COMMENT ON COLUMN gs_tenant_config.config_id IS '配置编号';
COMMENT ON COLUMN gs_tenant_config.audit_steps IS '审核步骤列表（key、name、passTo、returnTo）';
COMMENT ON COLUMN gs_tenant_config.reminder_hours_enabled IS '小时提醒开关';
COMMENT ON COLUMN gs_tenant_config.reminder_hours IS '承接后多少小时未开始则提醒';
COMMENT ON COLUMN gs_tenant_config.reminder_days_enabled IS '天数提醒开关';
COMMENT ON COLUMN gs_tenant_config.reminder_days IS '多少天未完成则提醒';
COMMENT ON COLUMN gs_tenant_config.qc_sample_rate IS 'QC 抽检比例（百分比）';
COMMENT ON COLUMN gs_tenant_config.price_approval_ratio IS '调价审批比例（上调超过基准价的百分比）';
COMMENT ON COLUMN gs_tenant_config.repeat_limit_months IS '同一访问员重复执行同一门店的限制月数';
COMMENT ON COLUMN gs_tenant_config.appeal_window_days IS '申诉窗口天数';
COMMENT ON COLUMN gs_tenant_config.tenant_id IS '租户编号';
COMMENT ON COLUMN gs_tenant_config.create_dept IS '创建部门';
COMMENT ON COLUMN gs_tenant_config.create_by IS '创建者';
COMMENT ON COLUMN gs_tenant_config.create_time IS '创建时间';
COMMENT ON COLUMN gs_tenant_config.update_by IS '更新者';
COMMENT ON COLUMN gs_tenant_config.update_time IS '更新时间';

CREATE TABLE gs_round (
    round_id           bigint                 NOT NULL,
    project_id         bigint                 NOT NULL,
    round_name         character varying(100) NOT NULL,
    version_id         bigint                 NOT NULL,
    start_date         date                   NOT NULL,
    end_date           date                   NOT NULL,
    admission_required boolean                DEFAULT false NOT NULL,
    status             character varying(20)  DEFAULT 'draft'::character varying NOT NULL,
    config_snapshot    jsonb,
    published_by       bigint,
    published_time     timestamp without time zone,
    del_flag           character(1)           DEFAULT '0'::bpchar,
    tenant_id   character varying(20)  DEFAULT '000000'::character varying,
    create_dept bigint,
    create_by   bigint,
    create_time timestamp without time zone,
    update_by   bigint,
    update_time timestamp without time zone,
    CONSTRAINT pk_gs_round PRIMARY KEY (round_id)
);
CREATE INDEX idx_gs_round_project ON gs_round (tenant_id, project_id);
CREATE INDEX idx_gs_round_status ON gs_round (tenant_id, status);
COMMENT ON TABLE gs_round IS '神访轮次（租户级）';
COMMENT ON COLUMN gs_round.round_id IS '轮次编号';
COMMENT ON COLUMN gs_round.project_id IS '所属项目';
COMMENT ON COLUMN gs_round.round_name IS '轮次名称';
COMMENT ON COLUMN gs_round.version_id IS '问卷版本';
COMMENT ON COLUMN gs_round.start_date IS '开始日期';
COMMENT ON COLUMN gs_round.end_date IS '结束日期';
COMMENT ON COLUMN gs_round.admission_required IS '是否要求准入';
COMMENT ON COLUMN gs_round.status IS '状态：draft 草稿，running 执行中，closing 收尾中，finished 已完结';
COMMENT ON COLUMN gs_round.config_snapshot IS '发布时复制的租户配置';
COMMENT ON COLUMN gs_round.published_by IS '发布人';
COMMENT ON COLUMN gs_round.published_time IS '发布时间';
COMMENT ON COLUMN gs_round.del_flag IS '删除标志：0 存在，1 已删除';
COMMENT ON COLUMN gs_round.tenant_id IS '租户编号';
COMMENT ON COLUMN gs_round.create_dept IS '创建部门';
COMMENT ON COLUMN gs_round.create_by IS '创建者';
COMMENT ON COLUMN gs_round.create_time IS '创建时间';
COMMENT ON COLUMN gs_round.update_by IS '更新者';
COMMENT ON COLUMN gs_round.update_time IS '更新时间';

CREATE TABLE gs_round_store (
    id          bigint         NOT NULL,
    round_id    bigint         NOT NULL,
    store_id    bigint         NOT NULL,
    base_price  numeric(10,2)  NOT NULL,
    tenant_id   character varying(20)  DEFAULT '000000'::character varying,
    create_dept bigint,
    create_by   bigint,
    create_time timestamp without time zone,
    update_by   bigint,
    update_time timestamp without time zone,
    CONSTRAINT pk_gs_round_store PRIMARY KEY (id)
);
CREATE UNIQUE INDEX uk_gs_round_store ON gs_round_store (tenant_id, round_id, store_id);
CREATE INDEX idx_gs_round_store_store ON gs_round_store (tenant_id, store_id);
COMMENT ON TABLE gs_round_store IS '神访当轮名单（租户级）';
COMMENT ON COLUMN gs_round_store.id IS '主键';
COMMENT ON COLUMN gs_round_store.round_id IS '轮次编号';
COMMENT ON COLUMN gs_round_store.store_id IS '门店编号';
COMMENT ON COLUMN gs_round_store.base_price IS '基准价';
COMMENT ON COLUMN gs_round_store.tenant_id IS '租户编号';
COMMENT ON COLUMN gs_round_store.create_dept IS '创建部门';
COMMENT ON COLUMN gs_round_store.create_by IS '创建者';
COMMENT ON COLUMN gs_round_store.create_time IS '创建时间';
COMMENT ON COLUMN gs_round_store.update_by IS '更新者';
COMMENT ON COLUMN gs_round_store.update_time IS '更新时间';

CREATE TABLE gs_task (
    task_id      bigint                 NOT NULL,
    round_id     bigint                 NOT NULL,
    project_id   bigint                 NOT NULL,
    store_id     bigint                 NOT NULL,
    store_code   character varying(64)  NOT NULL,
    store_name   character varying(100) NOT NULL,
    province     character varying(50),
    city         character varying(50),
    region       character varying(50),
    sub_region   character varying(50),
    address      character varying(255),
    base_price   numeric(10,2)          NOT NULL,
    final_price  numeric(10,2)          NOT NULL,
    version_id   bigint                 NOT NULL,
    visitor_id   bigint,
    status       character varying(20)  DEFAULT 'unassigned'::character varying NOT NULL,
    current_step character varying(32),
    ready_time   timestamp without time zone,
    cancel_reason character varying(500),
    tenant_id   character varying(20)  DEFAULT '000000'::character varying,
    create_dept bigint,
    create_by   bigint,
    create_time timestamp without time zone,
    update_by   bigint,
    update_time timestamp without time zone,
    CONSTRAINT pk_gs_task PRIMARY KEY (task_id)
);
CREATE UNIQUE INDEX uk_gs_task_round_store ON gs_task (tenant_id, round_id, store_id);
CREATE INDEX idx_gs_task_status ON gs_task (tenant_id, status);
CREATE INDEX idx_gs_task_city ON gs_task (tenant_id, city);
CREATE INDEX idx_gs_task_visitor ON gs_task (visitor_id, status);
CREATE INDEX idx_gs_task_store ON gs_task (tenant_id, store_id);
COMMENT ON TABLE gs_task IS '神访单店任务（租户级，不可删除，只能取消）';
COMMENT ON COLUMN gs_task.task_id IS '任务编号';
COMMENT ON COLUMN gs_task.round_id IS '轮次编号';
COMMENT ON COLUMN gs_task.project_id IS '项目编号';
COMMENT ON COLUMN gs_task.store_id IS '门店编号';
COMMENT ON COLUMN gs_task.store_code IS '门店编码快照';
COMMENT ON COLUMN gs_task.store_name IS '门店名称快照';
COMMENT ON COLUMN gs_task.province IS '省份快照';
COMMENT ON COLUMN gs_task.city IS '城市快照';
COMMENT ON COLUMN gs_task.region IS '大区快照';
COMMENT ON COLUMN gs_task.sub_region IS '小区快照';
COMMENT ON COLUMN gs_task.address IS '地址快照';
COMMENT ON COLUMN gs_task.base_price IS '基准价';
COMMENT ON COLUMN gs_task.final_price IS '最终单价';
COMMENT ON COLUMN gs_task.version_id IS '问卷版本';
COMMENT ON COLUMN gs_task.visitor_id IS '承接人（访问员），可空';
COMMENT ON COLUMN gs_task.status IS '状态：unassigned 待分配，gated 待准入，ready 待执行，doing 执行中，scoring 评分中，qc 待 QC，returned 待补正，released 已放行，cancelled 已取消';
COMMENT ON COLUMN gs_task.current_step IS '当前审核步骤';
COMMENT ON COLUMN gs_task.ready_time IS '进入待执行的时间，提醒计时用';
COMMENT ON COLUMN gs_task.cancel_reason IS '取消原因';
COMMENT ON COLUMN gs_task.tenant_id IS '租户编号';
COMMENT ON COLUMN gs_task.create_dept IS '创建部门';
COMMENT ON COLUMN gs_task.create_by IS '创建者';
COMMENT ON COLUMN gs_task.create_time IS '创建时间';
COMMENT ON COLUMN gs_task.update_by IS '更新者';
COMMENT ON COLUMN gs_task.update_time IS '更新时间';

CREATE TABLE gs_price_adjust (
    adjust_id      bigint                 NOT NULL,
    task_id        bigint                 NOT NULL,
    old_price      numeric(10,2)          NOT NULL,
    new_price      numeric(10,2)          NOT NULL,
    ratio          numeric(14,2),
    reason         character varying(500),
    status         character varying(20)  NOT NULL,
    applicant      bigint,
    approver       bigint,
    approve_time   timestamp without time zone,
    approve_remark character varying(500),
    tenant_id   character varying(20)  DEFAULT '000000'::character varying,
    create_dept bigint,
    create_by   bigint,
    create_time timestamp without time zone,
    update_by   bigint,
    update_time timestamp without time zone,
    CONSTRAINT pk_gs_price_adjust PRIMARY KEY (adjust_id)
);
CREATE INDEX idx_gs_price_adjust_task ON gs_price_adjust (tenant_id, task_id);
-- 同一任务同时只能有一条待审批记录
CREATE UNIQUE INDEX uk_gs_price_adjust_pending ON gs_price_adjust (tenant_id, task_id) WHERE status = 'pending';
COMMENT ON TABLE gs_price_adjust IS '神访调价记录（租户级）';
COMMENT ON COLUMN gs_price_adjust.adjust_id IS '调价编号';
COMMENT ON COLUMN gs_price_adjust.task_id IS '任务编号';
COMMENT ON COLUMN gs_price_adjust.old_price IS '调整前最终单价';
COMMENT ON COLUMN gs_price_adjust.new_price IS '调整后单价';
COMMENT ON COLUMN gs_price_adjust.ratio IS '相对基准价上调百分比，基准价为 0 时为空';
COMMENT ON COLUMN gs_price_adjust.reason IS '调价原因';
COMMENT ON COLUMN gs_price_adjust.status IS '状态：approved 已通过（含直接生效），pending 待审批，rejected 已驳回';
COMMENT ON COLUMN gs_price_adjust.applicant IS '申请人';
COMMENT ON COLUMN gs_price_adjust.approver IS '审批人';
COMMENT ON COLUMN gs_price_adjust.approve_time IS '审批时间';
COMMENT ON COLUMN gs_price_adjust.approve_remark IS '审批意见';
COMMENT ON COLUMN gs_price_adjust.tenant_id IS '租户编号';
COMMENT ON COLUMN gs_price_adjust.create_dept IS '创建部门';
COMMENT ON COLUMN gs_price_adjust.create_by IS '创建者';
COMMENT ON COLUMN gs_price_adjust.create_time IS '创建时间';
COMMENT ON COLUMN gs_price_adjust.update_by IS '更新者';
COMMENT ON COLUMN gs_price_adjust.update_time IS '更新时间';

CREATE TABLE gs_audit_log (
    log_id       bigint                 NOT NULL,
    biz_type     character varying(20)  NOT NULL,
    biz_id       bigint                 NOT NULL,
    action       character varying(32)  NOT NULL,
    before_value jsonb,
    after_value  jsonb,
    reason       character varying(500),
    operator     bigint,
    oper_time    timestamp without time zone NOT NULL,
    tenant_id   character varying(20)  DEFAULT '000000'::character varying,
    create_dept bigint,
    create_by   bigint,
    create_time timestamp without time zone,
    update_by   bigint,
    update_time timestamp without time zone,
    CONSTRAINT pk_gs_audit_log PRIMARY KEY (log_id)
);
CREATE INDEX idx_gs_audit_log_biz ON gs_audit_log (tenant_id, biz_type, biz_id);
COMMENT ON TABLE gs_audit_log IS '神访审计日志（租户级，只增不改）';
COMMENT ON COLUMN gs_audit_log.log_id IS '日志编号';
COMMENT ON COLUMN gs_audit_log.biz_type IS '业务类型：round、task、price 等';
COMMENT ON COLUMN gs_audit_log.biz_id IS '业务编号';
COMMENT ON COLUMN gs_audit_log.action IS '动作';
COMMENT ON COLUMN gs_audit_log.before_value IS '变更前';
COMMENT ON COLUMN gs_audit_log.after_value IS '变更后';
COMMENT ON COLUMN gs_audit_log.reason IS '原因';
COMMENT ON COLUMN gs_audit_log.operator IS '操作人，系统触发时为空';
COMMENT ON COLUMN gs_audit_log.oper_time IS '操作时间';
COMMENT ON COLUMN gs_audit_log.tenant_id IS '租户编号';
COMMENT ON COLUMN gs_audit_log.create_dept IS '创建部门';
COMMENT ON COLUMN gs_audit_log.create_by IS '创建者';
COMMENT ON COLUMN gs_audit_log.create_time IS '创建时间';
COMMENT ON COLUMN gs_audit_log.update_by IS '更新者';
COMMENT ON COLUMN gs_audit_log.update_time IS '更新时间';

-- 菜单：不放进任何租户套餐，上线时另行更新套餐
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (24000, '轮次与任务', 0, 24, 'gs-round', NULL, '', '1', '0', 'M', '0', '0', '', 'date', 103, 1, now(), NULL, NULL, '神访轮次与任务目录') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (24020, '轮次', 24000, 1, 'round', 'gs/round/index', '', '1', '0', 'C', '0', '0', 'gs:round:list', 'list', 103, 1, now(), NULL, NULL, '轮次菜单') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (24021, '轮次列表', 24020, 1, '', '', '', '1', '0', 'F', '0', '0', 'gs:round:list', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (24022, '轮次查询', 24020, 2, '', '', '', '1', '0', 'F', '0', '0', 'gs:round:query', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (24023, '轮次新增', 24020, 3, '', '', '', '1', '0', 'F', '0', '0', 'gs:round:add', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (24024, '轮次修改', 24020, 4, '', '', '', '1', '0', 'F', '0', '0', 'gs:round:edit', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (24025, '轮次删除', 24020, 5, '', '', '', '1', '0', 'F', '0', '0', 'gs:round:remove', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (24026, '轮次发布', 24020, 6, '', '', '', '1', '0', 'F', '0', '0', 'gs:round:publish', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (24027, '轮次状态', 24020, 7, '', '', '', '1', '0', 'F', '0', '0', 'gs:round:status', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (24040, '单店任务', 24000, 2, 'task', 'gs/task/index', '', '1', '0', 'C', '0', '0', 'gs:task:list', 'build', 103, 1, now(), NULL, NULL, '单店任务菜单') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (24041, '任务列表', 24040, 1, '', '', '', '1', '0', 'F', '0', '0', 'gs:task:list', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (24042, '任务查询', 24040, 2, '', '', '', '1', '0', 'F', '0', '0', 'gs:task:query', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (24043, '任务调价', 24040, 3, '', '', '', '1', '0', 'F', '0', '0', 'gs:task:price', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (24044, '调价审批', 24040, 4, '', '', '', '1', '0', 'F', '0', '0', 'gs:task:priceApprove', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (24045, '任务取消', 24040, 5, '', '', '', '1', '0', 'F', '0', '0', 'gs:task:cancel', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (24046, '任务撤回', 24040, 6, '', '', '', '1', '0', 'F', '0', '0', 'gs:task:withdraw', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (24060, '执行配置', 24000, 3, 'config', 'gs/config/index', '', '1', '0', 'C', '0', '0', 'gs:config:query', 'setting', 103, 1, now(), NULL, NULL, '执行配置菜单') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (24061, '配置查询', 24060, 1, '', '', '', '1', '0', 'F', '0', '0', 'gs:config:query', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (24062, '配置修改', 24060, 2, '', '', '', '1', '0', 'F', '0', '0', 'gs:config:edit', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
