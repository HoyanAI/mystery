-- 神访 B3：访问员认证资料、执行统计、平台黑名单与后台菜单
-- 依据：docs/plans/2026-12-13-神访整体开发规划.md 第 8 节 B3

ALTER TABLE gs_visitor
    ADD COLUMN real_name            character varying(50),
    ADD COLUMN id_card              character varying(255),
    ADD COLUMN id_card_hash         character varying(64),
    ADD COLUMN city                 character varying(50),
    ADD COLUMN commitment_version   character varying(20),
    ADD COLUMN commitment_signed_time timestamp without time zone,
    ADD COLUMN auth_submit_time     timestamp without time zone,
    ADD COLUMN auth_review_by       bigint,
    ADD COLUMN auth_review_time     timestamp without time zone,
    ADD COLUMN auth_reject_reason   character varying(500),
    ADD COLUMN completed_count      integer DEFAULT 0 NOT NULL,
    ADD COLUMN returned_count       integer DEFAULT 0 NOT NULL,
    ADD COLUMN withdrawn_count      integer DEFAULT 0 NOT NULL,
    ADD COLUMN abandoned_count      integer DEFAULT 0 NOT NULL,
    ADD COLUMN last_executed_date   date;

-- 同一身份证号只能被一个未删除的访问员使用
CREATE UNIQUE INDEX uk_gs_visitor_id_card_hash ON gs_visitor (id_card_hash) WHERE del_flag = '0' AND id_card_hash IS NOT NULL;

COMMENT ON COLUMN gs_visitor.status IS '账号状态：0 正常，1 停用，2 已拉黑';
COMMENT ON COLUMN gs_visitor.real_name IS '真实姓名';
COMMENT ON COLUMN gs_visitor.id_card IS '身份证号（应用层 AES 加密存储）';
COMMENT ON COLUMN gs_visitor.id_card_hash IS '身份证号规范化后的 HMAC-SHA256，用于判重和黑名单匹配';
COMMENT ON COLUMN gs_visitor.city IS '常驻城市';
COMMENT ON COLUMN gs_visitor.commitment_version IS '签署的承诺书版本';
COMMENT ON COLUMN gs_visitor.commitment_signed_time IS '承诺书签署时间';
COMMENT ON COLUMN gs_visitor.auth_submit_time IS '最近一次提交认证的时间';
COMMENT ON COLUMN gs_visitor.auth_review_by IS '审核人（后台用户编号）';
COMMENT ON COLUMN gs_visitor.auth_review_time IS '审核时间';
COMMENT ON COLUMN gs_visitor.auth_reject_reason IS '驳回原因';
COMMENT ON COLUMN gs_visitor.completed_count IS '已完成任务数';
COMMENT ON COLUMN gs_visitor.returned_count IS '被退回任务数';
COMMENT ON COLUMN gs_visitor.withdrawn_count IS '被撤回任务数';
COMMENT ON COLUMN gs_visitor.abandoned_count IS '放弃（超时）任务数';
COMMENT ON COLUMN gs_visitor.last_executed_date IS '最近一次执行任务的日期';

CREATE TABLE gs_visitor_blacklist (
    blacklist_id   bigint                 NOT NULL,
    id_card_hash   character varying(64)  NOT NULL,
    id_card        character varying(255) NOT NULL,
    real_name      character varying(50),
    visitor_id     bigint,
    reason         character varying(500) NOT NULL,
    status         character(1)           DEFAULT '0'::bpchar NOT NULL,
    release_by     bigint,
    release_time   timestamp without time zone,
    release_reason character varying(500),
    create_dept    bigint,
    create_by      bigint,
    create_time    timestamp without time zone,
    update_by      bigint,
    update_time    timestamp without time zone,
    CONSTRAINT pk_gs_visitor_blacklist PRIMARY KEY (blacklist_id)
);

-- 同一身份证号只能有一条生效记录
CREATE UNIQUE INDEX uk_gs_blacklist_active_hash ON gs_visitor_blacklist (id_card_hash) WHERE status = '0';
CREATE INDEX idx_gs_blacklist_visitor ON gs_visitor_blacklist (visitor_id);

COMMENT ON TABLE gs_visitor_blacklist IS '神访平台黑名单（平台级，不属于任何租户）';
COMMENT ON COLUMN gs_visitor_blacklist.blacklist_id IS '黑名单编号';
COMMENT ON COLUMN gs_visitor_blacklist.id_card_hash IS '身份证号规范化后的 HMAC-SHA256';
COMMENT ON COLUMN gs_visitor_blacklist.id_card IS '身份证号（应用层 AES 加密存储）';
COMMENT ON COLUMN gs_visitor_blacklist.real_name IS '姓名';
COMMENT ON COLUMN gs_visitor_blacklist.visitor_id IS '关联的访问员，直接按身份证号拉黑且无对应访问员时为空';
COMMENT ON COLUMN gs_visitor_blacklist.reason IS '拉黑原因';
COMMENT ON COLUMN gs_visitor_blacklist.status IS '状态：0 生效，1 已解除';
COMMENT ON COLUMN gs_visitor_blacklist.release_by IS '解除人（后台用户编号）';
COMMENT ON COLUMN gs_visitor_blacklist.release_time IS '解除时间';
COMMENT ON COLUMN gs_visitor_blacklist.release_reason IS '解除原因';
COMMENT ON COLUMN gs_visitor_blacklist.create_dept IS '创建部门';
COMMENT ON COLUMN gs_visitor_blacklist.create_by IS '创建者（拉黑人）';
COMMENT ON COLUMN gs_visitor_blacklist.create_time IS '创建时间（拉黑时间）';
COMMENT ON COLUMN gs_visitor_blacklist.update_by IS '更新者';
COMMENT ON COLUMN gs_visitor_blacklist.update_time IS '更新时间';

-- 菜单：不放进任何租户套餐，只有超级管理员和被授权的内部员工可见
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (20000, '访问员', 0, 20, 'gs-visitor', NULL, '', '1', '0', 'M', '0', '0', '', 'peoples', 103, 1, now(), NULL, NULL, '神访访问员目录') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (20020, '访问员', 20000, 1, 'visitor', 'gs/visitor/index', '', '1', '0', 'C', '0', '0', 'gs:visitor:list', 'user', 103, 1, now(), NULL, NULL, '访问员管理菜单') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (20021, '访问员查询', 20020, 1, '', '', '', '1', '0', 'F', '0', '0', 'gs:visitor:query', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (20022, '认证审核', 20020, 2, '', '', '', '1', '0', 'F', '0', '0', 'gs:visitor:audit', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (20023, '停用启用', 20020, 3, '', '', '', '1', '0', 'F', '0', '0', 'gs:visitor:edit', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (20024, '访问员导出', 20020, 4, '', '', '', '1', '0', 'F', '0', '0', 'gs:visitor:export', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (20040, '平台黑名单', 20000, 2, 'blacklist', 'gs/blacklist/index', '', '1', '0', 'C', '0', '0', 'gs:blacklist:list', 'lock', 103, 1, now(), NULL, NULL, '平台黑名单菜单') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (20041, '拉黑', 20040, 1, '', '', '', '1', '0', 'F', '0', '0', 'gs:blacklist:add', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (20042, '解除拉黑', 20040, 2, '', '', '', '1', '0', 'F', '0', '0', 'gs:blacklist:remove', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
