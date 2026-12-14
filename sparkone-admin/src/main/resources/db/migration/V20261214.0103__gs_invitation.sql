-- 神访 B8：邀请、准入、提醒去重、邮件记录、承接时间、邀请有效期配置与派店、邮件菜单
-- 依据：docs/plans/2026-12-13-神访整体开发规划.md 第 8 节 B8

CREATE TABLE gs_invitation (
    invitation_id bigint                 NOT NULL,
    task_id       bigint                 NOT NULL,
    round_id      bigint                 NOT NULL,
    visitor_id    bigint                 NOT NULL,
    status        character varying(20)  NOT NULL,
    sent_by       bigint,
    sent_time     timestamp without time zone NOT NULL,
    expire_time   timestamp without time zone NOT NULL,
    respond_time  timestamp without time zone,
    remark        character varying(500),
    tenant_id   character varying(20)  DEFAULT '000000'::character varying,
    create_dept bigint,
    create_by   bigint,
    create_time timestamp without time zone,
    update_by   bigint,
    update_time timestamp without time zone,
    CONSTRAINT pk_gs_invitation PRIMARY KEY (invitation_id)
);
-- 同一任务同一访问员只能有一条有效邀请（已发出、已接受、已选中）
CREATE UNIQUE INDEX uk_gs_invitation_active ON gs_invitation (tenant_id, task_id, visitor_id) WHERE status IN ('sent', 'accepted', 'selected');
CREATE INDEX idx_gs_invitation_visitor ON gs_invitation (visitor_id, status);
CREATE INDEX idx_gs_invitation_task ON gs_invitation (tenant_id, task_id);
CREATE INDEX idx_gs_invitation_expire ON gs_invitation (status, expire_time) WHERE status = 'sent';
COMMENT ON TABLE gs_invitation IS '神访邀请（交叉数据：带租户与访问员）';
COMMENT ON COLUMN gs_invitation.invitation_id IS '邀请编号';
COMMENT ON COLUMN gs_invitation.task_id IS '任务编号';
COMMENT ON COLUMN gs_invitation.round_id IS '轮次编号';
COMMENT ON COLUMN gs_invitation.visitor_id IS '访问员编号';
COMMENT ON COLUMN gs_invitation.status IS '状态：sent 已发出，accepted 已接受，rejected 已拒绝，expired 已过期，revoked 已撤销，selected 已选中，unselected 未选中';
COMMENT ON COLUMN gs_invitation.sent_by IS '发送人';
COMMENT ON COLUMN gs_invitation.sent_time IS '发送时间';
COMMENT ON COLUMN gs_invitation.expire_time IS '过期时间';
COMMENT ON COLUMN gs_invitation.respond_time IS '访问员响应时间';
COMMENT ON COLUMN gs_invitation.remark IS '备注';
COMMENT ON COLUMN gs_invitation.tenant_id IS '租户编号';
COMMENT ON COLUMN gs_invitation.create_dept IS '创建部门';
COMMENT ON COLUMN gs_invitation.create_by IS '创建者';
COMMENT ON COLUMN gs_invitation.create_time IS '创建时间';
COMMENT ON COLUMN gs_invitation.update_by IS '更新者';
COMMENT ON COLUMN gs_invitation.update_time IS '更新时间';

CREATE TABLE gs_admission (
    admission_id bigint                 NOT NULL,
    round_id     bigint                 NOT NULL,
    visitor_id   bigint                 NOT NULL,
    passed       boolean                DEFAULT false NOT NULL,
    passed_time  timestamp without time zone,
    source       character varying(20)  DEFAULT 'manual'::character varying NOT NULL,
    operator     bigint,
    tenant_id   character varying(20)  DEFAULT '000000'::character varying,
    create_dept bigint,
    create_by   bigint,
    create_time timestamp without time zone,
    update_by   bigint,
    update_time timestamp without time zone,
    CONSTRAINT pk_gs_admission PRIMARY KEY (admission_id)
);
CREATE UNIQUE INDEX uk_gs_admission ON gs_admission (tenant_id, round_id, visitor_id);
CREATE INDEX idx_gs_admission_visitor ON gs_admission (visitor_id);
COMMENT ON TABLE gs_admission IS '神访准入记录（交叉数据：带租户与访问员）';
COMMENT ON COLUMN gs_admission.admission_id IS '准入编号';
COMMENT ON COLUMN gs_admission.round_id IS '轮次编号';
COMMENT ON COLUMN gs_admission.visitor_id IS '访问员编号';
COMMENT ON COLUMN gs_admission.passed IS '是否通过';
COMMENT ON COLUMN gs_admission.passed_time IS '通过时间';
COMMENT ON COLUMN gs_admission.source IS '来源：manual 前台手工标记，以后可有 exam、external';
COMMENT ON COLUMN gs_admission.operator IS '操作人';
COMMENT ON COLUMN gs_admission.tenant_id IS '租户编号';
COMMENT ON COLUMN gs_admission.create_dept IS '创建部门';
COMMENT ON COLUMN gs_admission.create_by IS '创建者';
COMMENT ON COLUMN gs_admission.create_time IS '创建时间';
COMMENT ON COLUMN gs_admission.update_by IS '更新者';
COMMENT ON COLUMN gs_admission.update_time IS '更新时间';

CREATE TABLE gs_task_reminder (
    id          bigint                 NOT NULL,
    task_id     bigint                 NOT NULL,
    kind        character varying(10)  NOT NULL,
    ready_time  timestamp without time zone NOT NULL,
    sent_time   timestamp without time zone NOT NULL,
    tenant_id   character varying(20)  DEFAULT '000000'::character varying,
    create_dept bigint,
    create_by   bigint,
    create_time timestamp without time zone,
    update_by   bigint,
    update_time timestamp without time zone,
    CONSTRAINT pk_gs_task_reminder PRIMARY KEY (id)
);
-- 同一计时周期同一类提醒只发一次；撤回后重新计时，ready_time 不同，产生新的周期
CREATE UNIQUE INDEX uk_gs_task_reminder ON gs_task_reminder (task_id, kind, ready_time);
COMMENT ON TABLE gs_task_reminder IS '神访任务提醒去重记录（租户级）';
COMMENT ON COLUMN gs_task_reminder.id IS '主键';
COMMENT ON COLUMN gs_task_reminder.task_id IS '任务编号';
COMMENT ON COLUMN gs_task_reminder.kind IS '提醒类型：hours 小时提醒，days 天数提醒';
COMMENT ON COLUMN gs_task_reminder.ready_time IS '发送时任务的计时起点';
COMMENT ON COLUMN gs_task_reminder.sent_time IS '发送时间';
COMMENT ON COLUMN gs_task_reminder.tenant_id IS '租户编号';
COMMENT ON COLUMN gs_task_reminder.create_dept IS '创建部门';
COMMENT ON COLUMN gs_task_reminder.create_by IS '创建者';
COMMENT ON COLUMN gs_task_reminder.create_time IS '创建时间';
COMMENT ON COLUMN gs_task_reminder.update_by IS '更新者';
COMMENT ON COLUMN gs_task_reminder.update_time IS '更新时间';

CREATE TABLE gs_mail_log (
    mail_id     bigint                 NOT NULL,
    to_address  character varying(200) NOT NULL,
    subject     character varying(200) NOT NULL,
    content     text,
    biz_type    character varying(32),
    biz_id      bigint,
    status      character varying(10)  NOT NULL,
    error       character varying(500),
    send_time   timestamp without time zone NOT NULL,
    tenant_id   character varying(20)  DEFAULT '000000'::character varying,
    create_dept bigint,
    create_by   bigint,
    create_time timestamp without time zone,
    update_by   bigint,
    update_time timestamp without time zone,
    CONSTRAINT pk_gs_mail_log PRIMARY KEY (mail_id)
);
CREATE INDEX idx_gs_mail_log_tenant_time ON gs_mail_log (tenant_id, send_time DESC);
CREATE INDEX idx_gs_mail_log_biz ON gs_mail_log (tenant_id, biz_type, biz_id);
COMMENT ON TABLE gs_mail_log IS '神访邮件记录（租户级）';
COMMENT ON COLUMN gs_mail_log.mail_id IS '邮件记录编号';
COMMENT ON COLUMN gs_mail_log.to_address IS '收件地址';
COMMENT ON COLUMN gs_mail_log.subject IS '主题';
COMMENT ON COLUMN gs_mail_log.content IS '正文（纯文本）';
COMMENT ON COLUMN gs_mail_log.biz_type IS '业务类型：invitation、task、reminder 等';
COMMENT ON COLUMN gs_mail_log.biz_id IS '业务编号';
COMMENT ON COLUMN gs_mail_log.status IS '状态：sent 已发送，mocked 仅记录（开发环境），failed 失败';
COMMENT ON COLUMN gs_mail_log.error IS '失败原因';
COMMENT ON COLUMN gs_mail_log.send_time IS '发送时间';
COMMENT ON COLUMN gs_mail_log.tenant_id IS '租户编号';
COMMENT ON COLUMN gs_mail_log.create_dept IS '创建部门';
COMMENT ON COLUMN gs_mail_log.create_by IS '创建者';
COMMENT ON COLUMN gs_mail_log.create_time IS '创建时间';
COMMENT ON COLUMN gs_mail_log.update_by IS '更新者';
COMMENT ON COLUMN gs_mail_log.update_time IS '更新时间';

ALTER TABLE gs_tenant_config ADD COLUMN invitation_expire_hours integer DEFAULT 48 NOT NULL;
COMMENT ON COLUMN gs_tenant_config.invitation_expire_hours IS '邀请有效小时数';

-- 承接时间：确认承接人时写入，撤回时清空；候选人“最近承接时间”与重复限制的时间窗口用
ALTER TABLE gs_task ADD COLUMN assigned_time timestamp without time zone;
COMMENT ON COLUMN gs_task.assigned_time IS '确认承接人的时间，撤回时清空';
CREATE INDEX idx_gs_task_project_visitor ON gs_task (tenant_id, project_id, visitor_id);

-- 菜单：挂在 24000“轮次与任务”目录下，不放进任何租户套餐，上线时另行更新套餐
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (24080, '派店', 24000, 4, 'dispatch', 'gs/dispatch/index', '', '1', '0', 'C', '0', '0', 'gs:dispatch:list', 'peoples', 103, 1, now(), NULL, NULL, '派店菜单') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (24081, '派店查询', 24080, 1, '', '', '', '1', '0', 'F', '0', '0', 'gs:dispatch:list', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (24082, '发送邀请', 24080, 2, '', '', '', '1', '0', 'F', '0', '0', 'gs:dispatch:invite', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (24083, '确认承接人', 24080, 3, '', '', '', '1', '0', 'F', '0', '0', 'gs:dispatch:select', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (24084, '撤销邀请', 24080, 4, '', '', '', '1', '0', 'F', '0', '0', 'gs:dispatch:revoke', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (24085, '准入标记', 24080, 5, '', '', '', '1', '0', 'F', '0', '0', 'gs:dispatch:admission', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (24086, '手工触发定时任务', 24080, 6, '', '', '', '1', '0', 'F', '0', '0', 'gs:dispatch:job', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (24100, '邮件记录', 24000, 5, 'mail', 'gs/mail/index', '', '1', '0', 'C', '0', '0', 'gs:mail:list', 'email', 103, 1, now(), NULL, NULL, '邮件记录菜单') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (24101, '邮件查询', 24100, 1, '', '', '', '1', '0', 'F', '0', '0', 'gs:mail:list', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
