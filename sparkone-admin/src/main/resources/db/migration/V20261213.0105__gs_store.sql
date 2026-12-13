-- 神访 B4：门店库与后台菜单
-- 依据：docs/plans/2026-12-13-神访整体开发规划.md 第 8 节 B4

CREATE TABLE gs_store (
    store_id    bigint                 NOT NULL,
    tenant_id   character varying(20)  DEFAULT '000000'::character varying,
    store_code  character varying(64)  NOT NULL,
    store_name  character varying(100) NOT NULL,
    province    character varying(50),
    city        character varying(50)  NOT NULL,
    region      character varying(50),
    sub_region  character varying(50),
    address     character varying(255),
    status      character(1)           DEFAULT '0'::bpchar NOT NULL,
    remark      character varying(500),
    del_flag    character(1)           DEFAULT '0'::bpchar,
    create_dept bigint,
    create_by   bigint,
    create_time timestamp without time zone,
    update_by   bigint,
    update_time timestamp without time zone,
    CONSTRAINT pk_gs_store PRIMARY KEY (store_id)
);

-- 门店编码在租户内唯一（只算未删除记录），不同租户可以重复
CREATE UNIQUE INDEX uk_gs_store_code ON gs_store (tenant_id, store_code) WHERE del_flag = '0';
CREATE INDEX idx_gs_store_city ON gs_store (tenant_id, city);
CREATE INDEX idx_gs_store_region ON gs_store (tenant_id, region, sub_region);
CREATE INDEX idx_gs_store_status ON gs_store (tenant_id, status);

COMMENT ON TABLE gs_store IS '神访门店库（租户级）';
COMMENT ON COLUMN gs_store.store_id IS '门店编号';
COMMENT ON COLUMN gs_store.tenant_id IS '租户编号';
COMMENT ON COLUMN gs_store.store_code IS '门店编码，租户内唯一';
COMMENT ON COLUMN gs_store.store_name IS '门店名称';
COMMENT ON COLUMN gs_store.province IS '省份';
COMMENT ON COLUMN gs_store.city IS '城市';
COMMENT ON COLUMN gs_store.region IS '大区';
COMMENT ON COLUMN gs_store.sub_region IS '小区';
COMMENT ON COLUMN gs_store.address IS '地址';
COMMENT ON COLUMN gs_store.status IS '状态：0 启用，1 停用';
COMMENT ON COLUMN gs_store.remark IS '备注';
COMMENT ON COLUMN gs_store.del_flag IS '删除标志：0 存在，1 已删除';
COMMENT ON COLUMN gs_store.create_dept IS '创建部门';
COMMENT ON COLUMN gs_store.create_by IS '创建者';
COMMENT ON COLUMN gs_store.create_time IS '创建时间';
COMMENT ON COLUMN gs_store.update_by IS '更新者';
COMMENT ON COLUMN gs_store.update_time IS '更新时间';

-- 菜单：不放进任何租户套餐，只有超级管理员和被授权的内部员工可见
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (21000, '门店', 0, 21, 'gs-store', NULL, '', '1', '0', 'M', '0', '0', '', 'shop', 103, 1, now(), NULL, NULL, '神访门店目录') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (21020, '门店库', 21000, 1, 'store', 'gs/store/index', '', '1', '0', 'C', '0', '0', 'gs:store:list', 'build', 103, 1, now(), NULL, NULL, '门店库菜单') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (21021, '门店查询', 21020, 1, '', '', '', '1', '0', 'F', '0', '0', 'gs:store:query', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (21022, '门店新增', 21020, 2, '', '', '', '1', '0', 'F', '0', '0', 'gs:store:add', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (21023, '门店修改', 21020, 3, '', '', '', '1', '0', 'F', '0', '0', 'gs:store:edit', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (21024, '门店删除', 21020, 4, '', '', '', '1', '0', 'F', '0', '0', 'gs:store:remove', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (21025, '门店导入', 21020, 5, '', '', '', '1', '0', 'F', '0', '0', 'gs:store:import', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (21026, '门店导出', 21020, 6, '', '', '', '1', '0', 'F', '0', '0', 'gs:store:export', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
