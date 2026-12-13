-- 神访 B4：客户账号资料、门店授权与后台菜单、客户门户菜单
-- 依据：docs/plans/2026-12-13-神访整体开发规划.md 第 8 节 B4
-- 客户账号本身是品牌租户里的 sys_user，“客户”角色（role_key = gs_customer）在各租户第一次建客户账号时自动创建

CREATE TABLE gs_customer_profile (
    user_id            bigint                NOT NULL,
    tenant_id          character varying(20) DEFAULT '000000'::character varying,
    account_kind       character varying(10) DEFAULT 'main'::character varying NOT NULL,
    audio_allowed      character(1)          DEFAULT '0'::bpchar NOT NULL,
    attachment_allowed character(1)          DEFAULT '1'::bpchar NOT NULL,
    appeal_allowed     character(1)          DEFAULT '1'::bpchar NOT NULL,
    create_dept        bigint,
    create_by          bigint,
    create_time        timestamp without time zone,
    update_by          bigint,
    update_time        timestamp without time zone,
    CONSTRAINT pk_gs_customer_profile PRIMARY KEY (user_id)
);

CREATE INDEX idx_gs_customer_profile_tenant ON gs_customer_profile (tenant_id, account_kind);

COMMENT ON TABLE gs_customer_profile IS '神访客户账号资料（租户级，对应 sys_user）';
COMMENT ON COLUMN gs_customer_profile.user_id IS '用户编号，对应 sys_user.user_id';
COMMENT ON COLUMN gs_customer_profile.tenant_id IS '租户编号';
COMMENT ON COLUMN gs_customer_profile.account_kind IS '账号类型：main 总账号，sub 子账号';
COMMENT ON COLUMN gs_customer_profile.audio_allowed IS '是否可查看录音：0 否，1 是';
COMMENT ON COLUMN gs_customer_profile.attachment_allowed IS '是否可查看附件：0 否，1 是';
COMMENT ON COLUMN gs_customer_profile.appeal_allowed IS '是否可发起申诉：0 否，1 是';
COMMENT ON COLUMN gs_customer_profile.create_dept IS '创建部门';
COMMENT ON COLUMN gs_customer_profile.create_by IS '创建者';
COMMENT ON COLUMN gs_customer_profile.create_time IS '创建时间';
COMMENT ON COLUMN gs_customer_profile.update_by IS '更新者';
COMMENT ON COLUMN gs_customer_profile.update_time IS '更新时间';

CREATE TABLE gs_customer_store (
    id          bigint                NOT NULL,
    tenant_id   character varying(20) DEFAULT '000000'::character varying,
    user_id     bigint                NOT NULL,
    store_id    bigint                NOT NULL,
    create_dept bigint,
    create_by   bigint,
    create_time timestamp without time zone,
    update_by   bigint,
    update_time timestamp without time zone,
    CONSTRAINT pk_gs_customer_store PRIMARY KEY (id)
);

-- 同一账号同一门店只授权一次；授权跨轮次有效
CREATE UNIQUE INDEX uk_gs_customer_store ON gs_customer_store (tenant_id, user_id, store_id);
CREATE INDEX idx_gs_customer_store_store ON gs_customer_store (tenant_id, store_id);

COMMENT ON TABLE gs_customer_store IS '神访客户账号门店授权（租户级）';
COMMENT ON COLUMN gs_customer_store.id IS '主键';
COMMENT ON COLUMN gs_customer_store.tenant_id IS '租户编号';
COMMENT ON COLUMN gs_customer_store.user_id IS '客户账号的用户编号';
COMMENT ON COLUMN gs_customer_store.store_id IS '门店编号';
COMMENT ON COLUMN gs_customer_store.create_dept IS '创建部门';
COMMENT ON COLUMN gs_customer_store.create_by IS '创建者';
COMMENT ON COLUMN gs_customer_store.create_time IS '创建时间';
COMMENT ON COLUMN gs_customer_store.update_by IS '更新者';
COMMENT ON COLUMN gs_customer_store.update_time IS '更新时间';

-- 菜单：客户账号（22000 段）给员工用，不放进任何租户套餐；客户门户（26000 段）由应用在建客户角色时关联
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (22000, '客户账号', 0, 22, 'gs-customer', NULL, '', '1', '0', 'M', '0', '0', '', 'peoples', 103, 1, now(), NULL, NULL, '神访客户账号目录') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (22020, '客户账号', 22000, 1, 'customer', 'gs/customer/index', '', '1', '0', 'C', '0', '0', 'gs:customer:list', 'user', 103, 1, now(), NULL, NULL, '客户账号菜单') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (22021, '客户查询', 22020, 1, '', '', '', '1', '0', 'F', '0', '0', 'gs:customer:query', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (22022, '客户新增', 22020, 2, '', '', '', '1', '0', 'F', '0', '0', 'gs:customer:add', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (22023, '客户修改', 22020, 3, '', '', '', '1', '0', 'F', '0', '0', 'gs:customer:edit', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (22024, '客户授权', 22020, 4, '', '', '', '1', '0', 'F', '0', '0', 'gs:customer:auth', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (22025, '重置密码', 22020, 5, '', '', '', '1', '0', 'F', '0', '0', 'gs:customer:resetPwd', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (26000, '客户门户', 0, 26, 'gs-portal', NULL, '', '1', '0', 'M', '0', '0', '', 'monitor', 103, 1, now(), NULL, NULL, '神访客户门户目录，赋给各租户的客户角色') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (26001, '查看门户', 26000, 1, '', '', '', '1', '0', 'F', '0', '0', 'gs:portal:view', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
