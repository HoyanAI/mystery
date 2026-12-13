-- 神访：访问员（平台级，不带 tenant_id，已加入 tenant.excludes）与访问员端客户端
-- 依据：docs/mystery/02-实体与闭环梳理.md 第 4 节、06-账号与租户方案.md 第 2.3 节

CREATE TABLE gs_visitor (
    visitor_id  bigint                 NOT NULL,
    mobile      character varying(20)  NOT NULL,
    email       character varying(100) NOT NULL,
    password    character varying(100) NOT NULL,
    nick_name   character varying(50),
    auth_status character varying(20)  DEFAULT 'registered'::character varying NOT NULL,
    status      character(1)           DEFAULT '0'::bpchar NOT NULL,
    login_ip    character varying(128),
    login_date  timestamp without time zone,
    del_flag    character(1)           DEFAULT '0'::bpchar,
    create_dept bigint,
    create_by   bigint,
    create_time timestamp without time zone,
    update_by   bigint,
    update_time timestamp without time zone,
    remark      character varying(500),
    CONSTRAINT pk_gs_visitor PRIMARY KEY (visitor_id)
);

-- 手机号在平台内唯一（只看未删除的记录）
CREATE UNIQUE INDEX uk_gs_visitor_mobile ON gs_visitor (mobile) WHERE del_flag = '0';

COMMENT ON TABLE gs_visitor IS '神访访问员（平台级，不属于任何租户）';
COMMENT ON COLUMN gs_visitor.visitor_id IS '访问员编号';
COMMENT ON COLUMN gs_visitor.mobile IS '手机号，登录账号';
COMMENT ON COLUMN gs_visitor.email IS '邮箱，接收邀请和提醒';
COMMENT ON COLUMN gs_visitor.password IS '密码（BCrypt）';
COMMENT ON COLUMN gs_visitor.nick_name IS '昵称';
COMMENT ON COLUMN gs_visitor.auth_status IS '认证状态：registered 已注册，pending 待审核，verified 已认证，rejected 已驳回';
COMMENT ON COLUMN gs_visitor.status IS '账号状态：0 正常，1 停用';
COMMENT ON COLUMN gs_visitor.login_ip IS '最后登录 IP';
COMMENT ON COLUMN gs_visitor.login_date IS '最后登录时间';
COMMENT ON COLUMN gs_visitor.del_flag IS '删除标志：0 存在，1 删除';
COMMENT ON COLUMN gs_visitor.create_dept IS '创建部门';
COMMENT ON COLUMN gs_visitor.create_by IS '创建者';
COMMENT ON COLUMN gs_visitor.create_time IS '创建时间';
COMMENT ON COLUMN gs_visitor.update_by IS '更新者';
COMMENT ON COLUMN gs_visitor.update_time IS '更新时间';
COMMENT ON COLUMN gs_visitor.remark IS '备注';

-- 访问员端客户端：单独的 clientId，只授予访问员的两种登录方式。
-- 令牌里记录 clientid，请求时必须一致，所以访问员和后台用户的令牌不能互用。
-- client_secret 目前不参与校验，上线前与其他默认凭证一起轮换
INSERT INTO public.sys_client (id, client_id, client_key, client_secret, grant_type, device_type, active_timeout, timeout, status, del_flag, create_dept, create_by, create_time, update_by, update_time)
VALUES (3, '9f3c2a7e5b1d4c8e8a6f0b2d4e6c8a10', 'visitor', 'visitor-change-me', 'visitor_password,visitor_sms', 'h5', 1800, 604800, '0', '0', 103, 1, now(), 1, now())
ON CONFLICT (id) DO NOTHING;
