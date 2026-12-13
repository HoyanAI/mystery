-- 基线表结构：只含框架的系统表（sys_*）。从 SparkOne next-wsy@9249c0b1 的基线中提取，业务表不带。已执行的迁移脚本禁止修改。

CREATE FUNCTION public.cast_varchar_to_timestamp(character varying) RETURNS timestamp with time zone
    LANGUAGE sql STRICT
    AS $_$
select to_timestamp($1, 'yyyy-mm-dd hh24:mi:ss');
$_$;

CREATE CAST (character varying AS timestamp with time zone) WITH FUNCTION public.cast_varchar_to_timestamp(character varying) AS IMPLICIT;

CREATE TABLE public.sys_client (
    id bigint NOT NULL,
    client_id character varying(64) DEFAULT ''::character varying,
    client_key character varying(32) DEFAULT ''::character varying,
    client_secret character varying(255) DEFAULT ''::character varying,
    grant_type character varying(255) DEFAULT ''::character varying,
    device_type character varying(32) DEFAULT ''::character varying,
    active_timeout integer DEFAULT 1800,
    timeout integer DEFAULT 604800,
    status character(1) DEFAULT '0'::bpchar,
    del_flag character(1) DEFAULT '0'::bpchar,
    create_dept bigint,
    create_by bigint,
    create_time timestamp without time zone,
    update_by bigint,
    update_time timestamp without time zone
);

COMMENT ON TABLE public.sys_client IS '系统授权表';

COMMENT ON COLUMN public.sys_client.id IS '主键';

COMMENT ON COLUMN public.sys_client.client_id IS '客户端id';

COMMENT ON COLUMN public.sys_client.client_key IS '客户端key';

COMMENT ON COLUMN public.sys_client.client_secret IS '客户端秘钥';

COMMENT ON COLUMN public.sys_client.grant_type IS '授权类型';

COMMENT ON COLUMN public.sys_client.device_type IS '设备类型';

COMMENT ON COLUMN public.sys_client.active_timeout IS 'token活跃超时时间';

COMMENT ON COLUMN public.sys_client.timeout IS 'token固定超时';

COMMENT ON COLUMN public.sys_client.status IS '状态（0正常 1停用）';

COMMENT ON COLUMN public.sys_client.del_flag IS '删除标志（0代表存在 1代表删除）';

COMMENT ON COLUMN public.sys_client.create_dept IS '创建部门';

COMMENT ON COLUMN public.sys_client.create_by IS '创建者';

COMMENT ON COLUMN public.sys_client.create_time IS '创建时间';

COMMENT ON COLUMN public.sys_client.update_by IS '更新者';

COMMENT ON COLUMN public.sys_client.update_time IS '更新时间';

CREATE TABLE public.sys_config (
    config_id bigint NOT NULL,
    tenant_id character varying(20) DEFAULT '000000'::character varying,
    config_name character varying(100) DEFAULT ''::character varying,
    config_key character varying(100) DEFAULT ''::character varying,
    config_value character varying(500) DEFAULT ''::character varying,
    config_type character(1) DEFAULT 'N'::bpchar,
    create_dept bigint,
    create_by bigint,
    create_time timestamp without time zone,
    update_by bigint,
    update_time timestamp without time zone,
    remark character varying(500) DEFAULT NULL::character varying
);

COMMENT ON TABLE public.sys_config IS '参数配置表';

COMMENT ON COLUMN public.sys_config.config_id IS '参数主键';

COMMENT ON COLUMN public.sys_config.tenant_id IS '租户编号';

COMMENT ON COLUMN public.sys_config.config_name IS '参数名称';

COMMENT ON COLUMN public.sys_config.config_key IS '参数键名';

COMMENT ON COLUMN public.sys_config.config_value IS '参数键值';

COMMENT ON COLUMN public.sys_config.config_type IS '系统内置（Y是 N否）';

COMMENT ON COLUMN public.sys_config.create_dept IS '创建部门';

COMMENT ON COLUMN public.sys_config.create_by IS '创建者';

COMMENT ON COLUMN public.sys_config.create_time IS '创建时间';

COMMENT ON COLUMN public.sys_config.update_by IS '更新者';

COMMENT ON COLUMN public.sys_config.update_time IS '更新时间';

COMMENT ON COLUMN public.sys_config.remark IS '备注';

CREATE TABLE public.sys_dept (
    dept_id bigint NOT NULL,
    tenant_id character varying(20) DEFAULT '000000'::character varying,
    parent_id bigint DEFAULT 0,
    ancestors character varying(500) DEFAULT ''::character varying,
    dept_name character varying(30) DEFAULT ''::character varying,
    dept_category character varying(100) DEFAULT NULL::character varying,
    order_num integer DEFAULT 0,
    leader bigint,
    phone character varying(11) DEFAULT NULL::character varying,
    email character varying(50) DEFAULT NULL::character varying,
    status character(1) DEFAULT '0'::bpchar,
    del_flag character(1) DEFAULT '0'::bpchar,
    create_dept bigint,
    create_by bigint,
    create_time timestamp without time zone,
    update_by bigint,
    update_time timestamp without time zone,
    sso_source character varying(32),
    sso_external_id character varying(100)
);

COMMENT ON TABLE public.sys_dept IS '部门表';

COMMENT ON COLUMN public.sys_dept.dept_id IS '部门ID';

COMMENT ON COLUMN public.sys_dept.tenant_id IS '租户编号';

COMMENT ON COLUMN public.sys_dept.parent_id IS '父部门ID';

COMMENT ON COLUMN public.sys_dept.ancestors IS '祖级列表';

COMMENT ON COLUMN public.sys_dept.dept_name IS '部门名称';

COMMENT ON COLUMN public.sys_dept.dept_category IS '部门类别编码';

COMMENT ON COLUMN public.sys_dept.order_num IS '显示顺序';

COMMENT ON COLUMN public.sys_dept.leader IS '负责人';

COMMENT ON COLUMN public.sys_dept.phone IS '联系电话';

COMMENT ON COLUMN public.sys_dept.email IS '邮箱';

COMMENT ON COLUMN public.sys_dept.status IS '部门状态（0正常 1停用）';

COMMENT ON COLUMN public.sys_dept.del_flag IS '删除标志（0代表存在 1代表删除）';

COMMENT ON COLUMN public.sys_dept.create_dept IS '创建部门';

COMMENT ON COLUMN public.sys_dept.create_by IS '创建者';

COMMENT ON COLUMN public.sys_dept.create_time IS '创建时间';

COMMENT ON COLUMN public.sys_dept.update_by IS '更新者';

COMMENT ON COLUMN public.sys_dept.update_time IS '更新时间';

COMMENT ON COLUMN public.sys_dept.sso_source IS '同步来源 dingtalk/wecom/feishu，NULL 表示手工创建';

COMMENT ON COLUMN public.sys_dept.sso_external_id IS '平台方部门 ID';

CREATE TABLE public.sys_dict_data (
    dict_code bigint NOT NULL,
    tenant_id character varying(20) DEFAULT '000000'::character varying,
    dict_sort integer DEFAULT 0,
    dict_label character varying(100) DEFAULT ''::character varying,
    dict_value character varying(100) DEFAULT ''::character varying,
    dict_type character varying(100) DEFAULT ''::character varying,
    css_class character varying(100) DEFAULT NULL::character varying,
    list_class character varying(100) DEFAULT NULL::character varying,
    is_default character(1) DEFAULT 'N'::bpchar,
    create_dept bigint,
    create_by bigint,
    create_time timestamp without time zone,
    update_by bigint,
    update_time timestamp without time zone,
    remark character varying(500) DEFAULT NULL::character varying
);

COMMENT ON TABLE public.sys_dict_data IS '字典数据表';

COMMENT ON COLUMN public.sys_dict_data.dict_code IS '字典编码';

COMMENT ON COLUMN public.sys_dict_data.dict_sort IS '字典排序';

COMMENT ON COLUMN public.sys_dict_data.dict_label IS '字典标签';

COMMENT ON COLUMN public.sys_dict_data.dict_value IS '字典键值';

COMMENT ON COLUMN public.sys_dict_data.dict_type IS '字典类型';

COMMENT ON COLUMN public.sys_dict_data.css_class IS '样式属性（其他样式扩展）';

COMMENT ON COLUMN public.sys_dict_data.list_class IS '表格回显样式';

COMMENT ON COLUMN public.sys_dict_data.is_default IS '是否默认（Y是 N否）';

COMMENT ON COLUMN public.sys_dict_data.create_dept IS '创建部门';

COMMENT ON COLUMN public.sys_dict_data.create_by IS '创建者';

COMMENT ON COLUMN public.sys_dict_data.create_time IS '创建时间';

COMMENT ON COLUMN public.sys_dict_data.update_by IS '更新者';

COMMENT ON COLUMN public.sys_dict_data.update_time IS '更新时间';

COMMENT ON COLUMN public.sys_dict_data.remark IS '备注';

CREATE TABLE public.sys_dict_type (
    dict_id bigint NOT NULL,
    tenant_id character varying(20) DEFAULT '000000'::character varying,
    dict_name character varying(100) DEFAULT ''::character varying,
    dict_type character varying(100) DEFAULT ''::character varying,
    create_dept bigint,
    create_by bigint,
    create_time timestamp without time zone,
    update_by bigint,
    update_time timestamp without time zone,
    remark character varying(500) DEFAULT NULL::character varying
);

COMMENT ON TABLE public.sys_dict_type IS '字典类型表';

COMMENT ON COLUMN public.sys_dict_type.dict_id IS '字典主键';

COMMENT ON COLUMN public.sys_dict_type.tenant_id IS '租户编号';

COMMENT ON COLUMN public.sys_dict_type.dict_name IS '字典名称';

COMMENT ON COLUMN public.sys_dict_type.dict_type IS '字典类型';

COMMENT ON COLUMN public.sys_dict_type.create_dept IS '创建部门';

COMMENT ON COLUMN public.sys_dict_type.create_by IS '创建者';

COMMENT ON COLUMN public.sys_dict_type.create_time IS '创建时间';

COMMENT ON COLUMN public.sys_dict_type.update_by IS '更新者';

COMMENT ON COLUMN public.sys_dict_type.update_time IS '更新时间';

COMMENT ON COLUMN public.sys_dict_type.remark IS '备注';

CREATE TABLE public.sys_logininfor (
    info_id bigint NOT NULL,
    tenant_id character varying(20) DEFAULT '000000'::character varying,
    user_name character varying(50) DEFAULT ''::character varying,
    client_key character varying(32) DEFAULT ''::character varying,
    device_type character varying(32) DEFAULT ''::character varying,
    ipaddr character varying(128) DEFAULT ''::character varying,
    login_location character varying(255) DEFAULT ''::character varying,
    browser character varying(50) DEFAULT ''::character varying,
    os character varying(50) DEFAULT ''::character varying,
    status character(1) DEFAULT '0'::bpchar,
    msg character varying(255) DEFAULT ''::character varying,
    login_time timestamp without time zone
);

COMMENT ON TABLE public.sys_logininfor IS '系统访问记录';

COMMENT ON COLUMN public.sys_logininfor.info_id IS '访问ID';

COMMENT ON COLUMN public.sys_logininfor.tenant_id IS '租户编号';

COMMENT ON COLUMN public.sys_logininfor.user_name IS '用户账号';

COMMENT ON COLUMN public.sys_logininfor.client_key IS '客户端';

COMMENT ON COLUMN public.sys_logininfor.device_type IS '设备类型';

COMMENT ON COLUMN public.sys_logininfor.ipaddr IS '登录IP地址';

COMMENT ON COLUMN public.sys_logininfor.login_location IS '登录地点';

COMMENT ON COLUMN public.sys_logininfor.browser IS '浏览器类型';

COMMENT ON COLUMN public.sys_logininfor.os IS '操作系统';

COMMENT ON COLUMN public.sys_logininfor.status IS '登录状态（0成功 1失败）';

COMMENT ON COLUMN public.sys_logininfor.msg IS '提示消息';

COMMENT ON COLUMN public.sys_logininfor.login_time IS '访问时间';

CREATE TABLE public.sys_menu (
    menu_id bigint NOT NULL,
    menu_name character varying(50) NOT NULL,
    parent_id bigint DEFAULT 0,
    order_num integer DEFAULT 0,
    path character varying(200) DEFAULT ''::character varying,
    component character varying(255) DEFAULT NULL::character varying,
    query_param character varying(255) DEFAULT NULL::character varying,
    is_frame character(1) DEFAULT '1'::bpchar,
    is_cache character(1) DEFAULT '0'::bpchar,
    menu_type character(1) DEFAULT ''::bpchar,
    visible character(1) DEFAULT '0'::bpchar,
    status character(1) DEFAULT '0'::bpchar,
    perms character varying(100) DEFAULT NULL::character varying,
    icon character varying(100) DEFAULT '#'::character varying,
    create_dept bigint,
    create_by bigint,
    create_time timestamp without time zone,
    update_by bigint,
    update_time timestamp without time zone,
    remark character varying(500) DEFAULT ''::character varying
);

COMMENT ON TABLE public.sys_menu IS '菜单权限表';

COMMENT ON COLUMN public.sys_menu.menu_id IS '菜单ID';

COMMENT ON COLUMN public.sys_menu.menu_name IS '菜单名称';

COMMENT ON COLUMN public.sys_menu.parent_id IS '父菜单ID';

COMMENT ON COLUMN public.sys_menu.order_num IS '显示顺序';

COMMENT ON COLUMN public.sys_menu.path IS '路由地址';

COMMENT ON COLUMN public.sys_menu.component IS '组件路径';

COMMENT ON COLUMN public.sys_menu.query_param IS '路由参数';

COMMENT ON COLUMN public.sys_menu.is_frame IS '是否为外链（0是 1否）';

COMMENT ON COLUMN public.sys_menu.is_cache IS '是否缓存（0缓存 1不缓存）';

COMMENT ON COLUMN public.sys_menu.menu_type IS '菜单类型（M目录 C菜单 F按钮）';

COMMENT ON COLUMN public.sys_menu.visible IS '显示状态（0显示 1隐藏）';

COMMENT ON COLUMN public.sys_menu.status IS '菜单状态（0正常 1停用）';

COMMENT ON COLUMN public.sys_menu.perms IS '权限标识';

COMMENT ON COLUMN public.sys_menu.icon IS '菜单图标';

COMMENT ON COLUMN public.sys_menu.create_dept IS '创建部门';

COMMENT ON COLUMN public.sys_menu.create_by IS '创建者';

COMMENT ON COLUMN public.sys_menu.create_time IS '创建时间';

COMMENT ON COLUMN public.sys_menu.update_by IS '更新者';

COMMENT ON COLUMN public.sys_menu.update_time IS '更新时间';

COMMENT ON COLUMN public.sys_menu.remark IS '备注';

CREATE TABLE public.sys_notice (
    notice_id bigint NOT NULL,
    tenant_id character varying(20) DEFAULT '000000'::character varying,
    notice_title character varying(50) NOT NULL,
    notice_type character(1) NOT NULL,
    notice_content text,
    status character(1) DEFAULT '0'::bpchar,
    create_dept bigint,
    create_by bigint,
    create_time timestamp without time zone,
    update_by bigint,
    update_time timestamp without time zone,
    remark character varying(255) DEFAULT NULL::character varying
);

COMMENT ON TABLE public.sys_notice IS '通知公告表';

COMMENT ON COLUMN public.sys_notice.notice_id IS '公告ID';

COMMENT ON COLUMN public.sys_notice.tenant_id IS '租户编号';

COMMENT ON COLUMN public.sys_notice.notice_title IS '公告标题';

COMMENT ON COLUMN public.sys_notice.notice_type IS '公告类型（1通知 2公告）';

COMMENT ON COLUMN public.sys_notice.notice_content IS '公告内容';

COMMENT ON COLUMN public.sys_notice.status IS '公告状态（0正常 1关闭）';

COMMENT ON COLUMN public.sys_notice.create_dept IS '创建部门';

COMMENT ON COLUMN public.sys_notice.create_by IS '创建者';

COMMENT ON COLUMN public.sys_notice.create_time IS '创建时间';

COMMENT ON COLUMN public.sys_notice.update_by IS '更新者';

COMMENT ON COLUMN public.sys_notice.update_time IS '更新时间';

COMMENT ON COLUMN public.sys_notice.remark IS '备注';

CREATE TABLE public.sys_oper_log (
    oper_id bigint NOT NULL,
    tenant_id character varying(20) DEFAULT '000000'::character varying,
    title character varying(50) DEFAULT ''::character varying,
    business_type integer DEFAULT 0,
    method character varying(100) DEFAULT ''::character varying,
    request_method character varying(10) DEFAULT ''::character varying,
    operator_type integer DEFAULT 0,
    oper_name character varying(50) DEFAULT ''::character varying,
    dept_name character varying(50) DEFAULT ''::character varying,
    oper_url character varying(255) DEFAULT ''::character varying,
    oper_ip character varying(128) DEFAULT ''::character varying,
    oper_location character varying(255) DEFAULT ''::character varying,
    oper_param character varying(4000) DEFAULT ''::character varying,
    json_result character varying(4000) DEFAULT ''::character varying,
    status integer DEFAULT 0,
    error_msg character varying(4000) DEFAULT ''::character varying,
    oper_time timestamp without time zone,
    cost_time bigint DEFAULT 0
);

COMMENT ON TABLE public.sys_oper_log IS '操作日志记录';

COMMENT ON COLUMN public.sys_oper_log.oper_id IS '日志主键';

COMMENT ON COLUMN public.sys_oper_log.tenant_id IS '租户编号';

COMMENT ON COLUMN public.sys_oper_log.title IS '模块标题';

COMMENT ON COLUMN public.sys_oper_log.business_type IS '业务类型（0其它 1新增 2修改 3删除）';

COMMENT ON COLUMN public.sys_oper_log.method IS '方法名称';

COMMENT ON COLUMN public.sys_oper_log.request_method IS '请求方式';

COMMENT ON COLUMN public.sys_oper_log.operator_type IS '操作类别（0其它 1后台用户 2手机端用户）';

COMMENT ON COLUMN public.sys_oper_log.oper_name IS '操作人员';

COMMENT ON COLUMN public.sys_oper_log.dept_name IS '部门名称';

COMMENT ON COLUMN public.sys_oper_log.oper_url IS '请求URL';

COMMENT ON COLUMN public.sys_oper_log.oper_ip IS '主机地址';

COMMENT ON COLUMN public.sys_oper_log.oper_location IS '操作地点';

COMMENT ON COLUMN public.sys_oper_log.oper_param IS '请求参数';

COMMENT ON COLUMN public.sys_oper_log.json_result IS '返回参数';

COMMENT ON COLUMN public.sys_oper_log.status IS '操作状态（0正常 1异常）';

COMMENT ON COLUMN public.sys_oper_log.error_msg IS '错误消息';

COMMENT ON COLUMN public.sys_oper_log.oper_time IS '操作时间';

COMMENT ON COLUMN public.sys_oper_log.cost_time IS '消耗时间';

CREATE TABLE public.sys_oss (
    oss_id bigint NOT NULL,
    tenant_id character varying(20) DEFAULT '000000'::character varying,
    file_name character varying(255) DEFAULT ''::character varying NOT NULL,
    original_name character varying(255) DEFAULT ''::character varying NOT NULL,
    file_suffix character varying(10) DEFAULT ''::character varying NOT NULL,
    url character varying(500) DEFAULT ''::character varying NOT NULL,
    ext1 character varying(500) DEFAULT ''::character varying,
    create_dept bigint,
    create_by bigint,
    create_time timestamp without time zone,
    update_by bigint,
    update_time timestamp without time zone,
    service character varying(20) DEFAULT 'minio'::character varying,
    file_hash character varying(64),
    file_size bigint
);

COMMENT ON TABLE public.sys_oss IS 'OSS对象存储表';

COMMENT ON COLUMN public.sys_oss.oss_id IS '对象存储主键';

COMMENT ON COLUMN public.sys_oss.tenant_id IS '租户编码';

COMMENT ON COLUMN public.sys_oss.file_name IS '文件名';

COMMENT ON COLUMN public.sys_oss.original_name IS '原名';

COMMENT ON COLUMN public.sys_oss.file_suffix IS '文件后缀名';

COMMENT ON COLUMN public.sys_oss.url IS 'URL地址';

COMMENT ON COLUMN public.sys_oss.ext1 IS '扩展字段';

COMMENT ON COLUMN public.sys_oss.create_dept IS '创建部门';

COMMENT ON COLUMN public.sys_oss.create_by IS '上传人';

COMMENT ON COLUMN public.sys_oss.create_time IS '创建时间';

COMMENT ON COLUMN public.sys_oss.update_by IS '更新者';

COMMENT ON COLUMN public.sys_oss.update_time IS '更新时间';

COMMENT ON COLUMN public.sys_oss.service IS '服务商';

COMMENT ON COLUMN public.sys_oss.file_hash IS '文件 SHA-256 指纹，用于同租户内去重';

COMMENT ON COLUMN public.sys_oss.file_size IS '文件字节数';

CREATE TABLE public.sys_oss_config (
    oss_config_id bigint NOT NULL,
    tenant_id character varying(20) DEFAULT '000000'::character varying,
    config_key character varying(20) DEFAULT ''::character varying NOT NULL,
    access_key character varying(255) DEFAULT ''::character varying,
    secret_key character varying(255) DEFAULT ''::character varying,
    bucket_name character varying(255) DEFAULT ''::character varying,
    prefix character varying(255) DEFAULT ''::character varying,
    endpoint character varying(255) DEFAULT ''::character varying,
    domain character varying(255) DEFAULT ''::character varying,
    is_https character(1) DEFAULT 'N'::bpchar,
    region character varying(255) DEFAULT ''::character varying,
    access_policy character(1) DEFAULT '1'::bpchar NOT NULL,
    status character(1) DEFAULT '1'::bpchar,
    ext1 character varying(255) DEFAULT ''::character varying,
    create_dept bigint,
    create_by bigint,
    create_time timestamp without time zone,
    update_by bigint,
    update_time timestamp without time zone,
    remark character varying(500) DEFAULT ''::character varying
);

COMMENT ON TABLE public.sys_oss_config IS '对象存储配置表';

COMMENT ON COLUMN public.sys_oss_config.oss_config_id IS '主键';

COMMENT ON COLUMN public.sys_oss_config.tenant_id IS '租户编码';

COMMENT ON COLUMN public.sys_oss_config.config_key IS '配置key';

COMMENT ON COLUMN public.sys_oss_config.access_key IS 'accessKey';

COMMENT ON COLUMN public.sys_oss_config.secret_key IS '秘钥';

COMMENT ON COLUMN public.sys_oss_config.bucket_name IS '桶名称';

COMMENT ON COLUMN public.sys_oss_config.prefix IS '前缀';

COMMENT ON COLUMN public.sys_oss_config.endpoint IS '访问站点';

COMMENT ON COLUMN public.sys_oss_config.domain IS '自定义域名';

COMMENT ON COLUMN public.sys_oss_config.is_https IS '是否https（Y=是,N=否）';

COMMENT ON COLUMN public.sys_oss_config.region IS '域';

COMMENT ON COLUMN public.sys_oss_config.access_policy IS '桶权限类型(0=private 1=public 2=custom)';

COMMENT ON COLUMN public.sys_oss_config.status IS '是否默认（0=是,1=否）';

COMMENT ON COLUMN public.sys_oss_config.ext1 IS '扩展字段';

COMMENT ON COLUMN public.sys_oss_config.create_dept IS '创建部门';

COMMENT ON COLUMN public.sys_oss_config.create_by IS '创建者';

COMMENT ON COLUMN public.sys_oss_config.create_time IS '创建时间';

COMMENT ON COLUMN public.sys_oss_config.update_by IS '更新者';

COMMENT ON COLUMN public.sys_oss_config.update_time IS '更新时间';

COMMENT ON COLUMN public.sys_oss_config.remark IS '备注';

CREATE TABLE public.sys_post (
    post_id bigint NOT NULL,
    tenant_id character varying(20) DEFAULT '000000'::character varying,
    dept_id bigint,
    post_code character varying(64) NOT NULL,
    post_category character varying(100) DEFAULT NULL::character varying,
    post_name character varying(50) NOT NULL,
    post_sort integer NOT NULL,
    status character(1) NOT NULL,
    create_dept bigint,
    create_by bigint,
    create_time timestamp without time zone,
    update_by bigint,
    update_time timestamp without time zone,
    remark character varying(500) DEFAULT NULL::character varying
);

COMMENT ON TABLE public.sys_post IS '岗位信息表';

COMMENT ON COLUMN public.sys_post.post_id IS '岗位ID';

COMMENT ON COLUMN public.sys_post.tenant_id IS '租户编号';

COMMENT ON COLUMN public.sys_post.dept_id IS '部门id';

COMMENT ON COLUMN public.sys_post.post_code IS '岗位编码';

COMMENT ON COLUMN public.sys_post.post_category IS '岗位类别编码';

COMMENT ON COLUMN public.sys_post.post_name IS '岗位名称';

COMMENT ON COLUMN public.sys_post.post_sort IS '显示顺序';

COMMENT ON COLUMN public.sys_post.status IS '状态（0正常 1停用）';

COMMENT ON COLUMN public.sys_post.create_dept IS '创建部门';

COMMENT ON COLUMN public.sys_post.create_by IS '创建者';

COMMENT ON COLUMN public.sys_post.create_time IS '创建时间';

COMMENT ON COLUMN public.sys_post.update_by IS '更新者';

COMMENT ON COLUMN public.sys_post.update_time IS '更新时间';

COMMENT ON COLUMN public.sys_post.remark IS '备注';

CREATE TABLE public.sys_role (
    role_id bigint NOT NULL,
    tenant_id character varying(20) DEFAULT '000000'::character varying,
    role_name character varying(30) NOT NULL,
    role_key character varying(100) NOT NULL,
    role_sort integer NOT NULL,
    data_scope character(1) DEFAULT '1'::bpchar,
    menu_check_strictly boolean DEFAULT true,
    dept_check_strictly boolean DEFAULT true,
    status character(1) NOT NULL,
    del_flag character(1) DEFAULT '0'::bpchar,
    create_dept bigint,
    create_by bigint,
    create_time timestamp without time zone,
    update_by bigint,
    update_time timestamp without time zone,
    remark character varying(500) DEFAULT NULL::character varying
);

COMMENT ON TABLE public.sys_role IS '角色信息表';

COMMENT ON COLUMN public.sys_role.role_id IS '角色ID';

COMMENT ON COLUMN public.sys_role.tenant_id IS '租户编号';

COMMENT ON COLUMN public.sys_role.role_name IS '角色名称';

COMMENT ON COLUMN public.sys_role.role_key IS '角色权限字符串';

COMMENT ON COLUMN public.sys_role.role_sort IS '显示顺序';

COMMENT ON COLUMN public.sys_role.data_scope IS '数据范围（1：全部数据权限 2：自定数据权限 3：本部门数据权限 4：本部门及以下数据权限 5：仅本人数据权限 6：部门及以下或本人数据权限）';

COMMENT ON COLUMN public.sys_role.menu_check_strictly IS '菜单树选择项是否关联显示';

COMMENT ON COLUMN public.sys_role.dept_check_strictly IS '部门树选择项是否关联显示';

COMMENT ON COLUMN public.sys_role.status IS '角色状态（0正常 1停用）';

COMMENT ON COLUMN public.sys_role.del_flag IS '删除标志（0代表存在 1代表删除）';

COMMENT ON COLUMN public.sys_role.create_dept IS '创建部门';

COMMENT ON COLUMN public.sys_role.create_by IS '创建者';

COMMENT ON COLUMN public.sys_role.create_time IS '创建时间';

COMMENT ON COLUMN public.sys_role.update_by IS '更新者';

COMMENT ON COLUMN public.sys_role.update_time IS '更新时间';

COMMENT ON COLUMN public.sys_role.remark IS '备注';

CREATE TABLE public.sys_role_dept (
    role_id bigint NOT NULL,
    dept_id bigint NOT NULL
);

COMMENT ON TABLE public.sys_role_dept IS '角色和部门关联表';

COMMENT ON COLUMN public.sys_role_dept.role_id IS '角色ID';

COMMENT ON COLUMN public.sys_role_dept.dept_id IS '部门ID';

CREATE TABLE public.sys_role_menu (
    role_id bigint NOT NULL,
    menu_id bigint NOT NULL
);

COMMENT ON TABLE public.sys_role_menu IS '角色和菜单关联表';

COMMENT ON COLUMN public.sys_role_menu.role_id IS '角色ID';

COMMENT ON COLUMN public.sys_role_menu.menu_id IS '菜单ID';

CREATE TABLE public.sys_social (
    id bigint NOT NULL,
    user_id bigint NOT NULL,
    tenant_id character varying(20) DEFAULT '000000'::character varying,
    auth_id character varying(255) NOT NULL,
    source character varying(255) NOT NULL,
    open_id character varying(255) DEFAULT NULL::character varying,
    user_name character varying(64) NOT NULL,
    nick_name character varying(64) DEFAULT ''::character varying,
    email character varying(255) DEFAULT ''::character varying,
    avatar character varying(500) DEFAULT ''::character varying,
    access_token character varying(2000) NOT NULL,
    expire_in bigint,
    refresh_token character varying(2000) DEFAULT NULL::character varying,
    access_code character varying(255) DEFAULT NULL::character varying,
    union_id character varying(255) DEFAULT NULL::character varying,
    scope character varying(255) DEFAULT NULL::character varying,
    token_type character varying(255) DEFAULT NULL::character varying,
    id_token character varying(2000) DEFAULT NULL::character varying,
    mac_algorithm character varying(255) DEFAULT NULL::character varying,
    mac_key character varying(255) DEFAULT NULL::character varying,
    code character varying(255) DEFAULT NULL::character varying,
    oauth_token character varying(255) DEFAULT NULL::character varying,
    oauth_token_secret character varying(255) DEFAULT NULL::character varying,
    create_dept bigint,
    create_by bigint,
    create_time timestamp without time zone,
    update_by bigint,
    update_time timestamp without time zone,
    del_flag character(1) DEFAULT '0'::bpchar
);

COMMENT ON TABLE public.sys_social IS '社会化关系表';

COMMENT ON COLUMN public.sys_social.id IS '主键';

COMMENT ON COLUMN public.sys_social.user_id IS '用户ID';

COMMENT ON COLUMN public.sys_social.tenant_id IS '租户id';

COMMENT ON COLUMN public.sys_social.auth_id IS '平台+平台唯一id';

COMMENT ON COLUMN public.sys_social.source IS '用户来源';

COMMENT ON COLUMN public.sys_social.open_id IS '平台编号唯一id';

COMMENT ON COLUMN public.sys_social.user_name IS '登录账号';

COMMENT ON COLUMN public.sys_social.nick_name IS '用户昵称';

COMMENT ON COLUMN public.sys_social.email IS '用户邮箱';

COMMENT ON COLUMN public.sys_social.avatar IS '头像地址';

COMMENT ON COLUMN public.sys_social.access_token IS '用户的授权令牌';

COMMENT ON COLUMN public.sys_social.expire_in IS '用户的授权令牌的有效期，部分平台可能没有';

COMMENT ON COLUMN public.sys_social.refresh_token IS '刷新令牌，部分平台可能没有';

COMMENT ON COLUMN public.sys_social.access_code IS '平台的授权信息，部分平台可能没有';

COMMENT ON COLUMN public.sys_social.union_id IS '用户的 unionid';

COMMENT ON COLUMN public.sys_social.scope IS '授予的权限，部分平台可能没有';

COMMENT ON COLUMN public.sys_social.token_type IS '个别平台的授权信息，部分平台可能没有';

COMMENT ON COLUMN public.sys_social.id_token IS 'id token，部分平台可能没有';

COMMENT ON COLUMN public.sys_social.mac_algorithm IS '小米平台用户的附带属性，部分平台可能没有';

COMMENT ON COLUMN public.sys_social.mac_key IS '小米平台用户的附带属性，部分平台可能没有';

COMMENT ON COLUMN public.sys_social.code IS '用户的授权code，部分平台可能没有';

COMMENT ON COLUMN public.sys_social.oauth_token IS 'Twitter平台用户的附带属性，部分平台可能没有';

COMMENT ON COLUMN public.sys_social.oauth_token_secret IS 'Twitter平台用户的附带属性，部分平台可能没有';

COMMENT ON COLUMN public.sys_social.create_dept IS '创建部门';

COMMENT ON COLUMN public.sys_social.create_by IS '创建者';

COMMENT ON COLUMN public.sys_social.create_time IS '创建时间';

COMMENT ON COLUMN public.sys_social.update_by IS '更新者';

COMMENT ON COLUMN public.sys_social.update_time IS '更新时间';

COMMENT ON COLUMN public.sys_social.del_flag IS '删除标志（0代表存在 1代表删除）';

CREATE TABLE public.sys_tenant (
    id bigint NOT NULL,
    tenant_id character varying(20) NOT NULL,
    contact_user_name character varying(20) DEFAULT NULL::character varying,
    contact_phone character varying(20) DEFAULT NULL::character varying,
    company_name character varying(30) DEFAULT NULL::character varying,
    license_number character varying(30) DEFAULT NULL::character varying,
    address character varying(200) DEFAULT NULL::character varying,
    intro character varying(200) DEFAULT NULL::character varying,
    domain character varying(200) DEFAULT NULL::character varying,
    remark character varying(200) DEFAULT NULL::character varying,
    package_id bigint,
    expire_time timestamp without time zone,
    account_count integer DEFAULT '-1'::integer,
    status character(1) DEFAULT '0'::bpchar,
    del_flag character(1) DEFAULT '0'::bpchar,
    create_dept bigint,
    create_by bigint,
    create_time timestamp without time zone,
    update_by bigint,
    update_time timestamp without time zone,
    tenant_code character varying(32),
    login_mode character varying(16) DEFAULT 'BOTH'::character varying NOT NULL,
    logo_url character varying(500),
    brand_name character varying(100)
);

COMMENT ON TABLE public.sys_tenant IS '租户表';

COMMENT ON COLUMN public.sys_tenant.tenant_id IS '租户编号';

COMMENT ON COLUMN public.sys_tenant.contact_phone IS '联系电话';

COMMENT ON COLUMN public.sys_tenant.company_name IS '联系人';

COMMENT ON COLUMN public.sys_tenant.license_number IS '统一社会信用代码';

COMMENT ON COLUMN public.sys_tenant.address IS '地址';

COMMENT ON COLUMN public.sys_tenant.intro IS '企业简介';

COMMENT ON COLUMN public.sys_tenant.domain IS '域名';

COMMENT ON COLUMN public.sys_tenant.remark IS '备注';

COMMENT ON COLUMN public.sys_tenant.package_id IS '租户套餐编号';

COMMENT ON COLUMN public.sys_tenant.expire_time IS '过期时间';

COMMENT ON COLUMN public.sys_tenant.account_count IS '用户数量（-1不限制）';

COMMENT ON COLUMN public.sys_tenant.status IS '租户状态（0正常 1停用）';

COMMENT ON COLUMN public.sys_tenant.del_flag IS '删除标志（0代表存在 1代表删除）';

COMMENT ON COLUMN public.sys_tenant.create_dept IS '创建部门';

COMMENT ON COLUMN public.sys_tenant.create_by IS '创建者';

COMMENT ON COLUMN public.sys_tenant.create_time IS '创建时间';

COMMENT ON COLUMN public.sys_tenant.update_by IS '更新者';

COMMENT ON COLUMN public.sys_tenant.update_time IS '更新时间';

COMMENT ON COLUMN public.sys_tenant.tenant_code IS '租户短代码（子域名前缀，全小写字母数字）';

COMMENT ON COLUMN public.sys_tenant.login_mode IS '登录方式 PASSWORD_ONLY/SSO_ONLY/BOTH';

COMMENT ON COLUMN public.sys_tenant.logo_url IS '租户 logo（登录页、顶栏显示）';

COMMENT ON COLUMN public.sys_tenant.brand_name IS '品牌名称（登录页标题，空则用 companyName）';

CREATE TABLE public.sys_tenant_package (
    package_id bigint NOT NULL,
    package_name character varying(20) DEFAULT ''::character varying,
    menu_ids character varying(3000) DEFAULT ''::character varying,
    remark character varying(200) DEFAULT ''::character varying,
    menu_check_strictly boolean DEFAULT true,
    status character(1) DEFAULT '0'::bpchar,
    del_flag character(1) DEFAULT '0'::bpchar,
    create_dept bigint,
    create_by bigint,
    create_time timestamp without time zone,
    update_by bigint,
    update_time timestamp without time zone
);

COMMENT ON TABLE public.sys_tenant_package IS '租户套餐表';

COMMENT ON COLUMN public.sys_tenant_package.package_id IS '租户套餐id';

COMMENT ON COLUMN public.sys_tenant_package.package_name IS '套餐名称';

COMMENT ON COLUMN public.sys_tenant_package.menu_ids IS '关联菜单id';

COMMENT ON COLUMN public.sys_tenant_package.remark IS '备注';

COMMENT ON COLUMN public.sys_tenant_package.status IS '状态（0正常 1停用）';

COMMENT ON COLUMN public.sys_tenant_package.del_flag IS '删除标志（0代表存在 1代表删除）';

COMMENT ON COLUMN public.sys_tenant_package.create_dept IS '创建部门';

COMMENT ON COLUMN public.sys_tenant_package.create_by IS '创建者';

COMMENT ON COLUMN public.sys_tenant_package.create_time IS '创建时间';

COMMENT ON COLUMN public.sys_tenant_package.update_by IS '更新者';

COMMENT ON COLUMN public.sys_tenant_package.update_time IS '更新时间';

CREATE TABLE public.sys_tenant_sso_config (
    id bigint NOT NULL,
    tenant_id character varying(20) NOT NULL,
    platform character varying(32) NOT NULL,
    app_id character varying(200),
    app_secret character varying(500),
    corp_id character varying(200),
    agent_id character varying(100),
    redirect_uri character varying(500),
    sync_enabled boolean DEFAULT true NOT NULL,
    login_enabled boolean DEFAULT true NOT NULL,
    is_dept_master boolean DEFAULT false NOT NULL,
    extra_config jsonb,
    create_dept bigint,
    create_by bigint,
    create_time timestamp without time zone,
    update_by bigint,
    update_time timestamp without time zone
);

COMMENT ON TABLE public.sys_tenant_sso_config IS '租户第三方登录/同步配置';

COMMENT ON COLUMN public.sys_tenant_sso_config.id IS '主键（自增）';

COMMENT ON COLUMN public.sys_tenant_sso_config.tenant_id IS '租户ID';

COMMENT ON COLUMN public.sys_tenant_sso_config.platform IS '平台 dingtalk/wecom/feishu';

COMMENT ON COLUMN public.sys_tenant_sso_config.app_id IS '应用 AppKey / ClientId';

COMMENT ON COLUMN public.sys_tenant_sso_config.app_secret IS '应用 AppSecret（AES 加密存储）';

COMMENT ON COLUMN public.sys_tenant_sso_config.corp_id IS '企业 ID';

COMMENT ON COLUMN public.sys_tenant_sso_config.agent_id IS '自建应用 AgentId';

COMMENT ON COLUMN public.sys_tenant_sso_config.redirect_uri IS 'OAuth 回调地址';

COMMENT ON COLUMN public.sys_tenant_sso_config.sync_enabled IS '是否开启通讯录同步';

COMMENT ON COLUMN public.sys_tenant_sso_config.login_enabled IS '是否允许此平台登录';

COMMENT ON COLUMN public.sys_tenant_sso_config.is_dept_master IS '是否为部门架构权威源（每租户只允许一个为 true）';

COMMENT ON COLUMN public.sys_tenant_sso_config.extra_config IS '其他扩展配置（JSONB）';

CREATE SEQUENCE public.sys_tenant_sso_config_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;

ALTER SEQUENCE public.sys_tenant_sso_config_id_seq OWNED BY public.sys_tenant_sso_config.id;

CREATE TABLE public.sys_tenant_sso_sync_log (
    id bigint NOT NULL,
    tenant_id character varying(20) NOT NULL,
    platform character varying(32) NOT NULL,
    trigger_type character varying(16) NOT NULL,
    status character varying(16) NOT NULL,
    total_count integer DEFAULT 0 NOT NULL,
    created_count integer DEFAULT 0 NOT NULL,
    updated_count integer DEFAULT 0 NOT NULL,
    failed_count integer DEFAULT 0 NOT NULL,
    error_message text,
    cost_ms bigint,
    create_time timestamp without time zone NOT NULL,
    create_dept bigint,
    create_by bigint,
    update_by bigint,
    update_time timestamp without time zone
);

COMMENT ON TABLE public.sys_tenant_sso_sync_log IS '租户 SSO 同步日志';

COMMENT ON COLUMN public.sys_tenant_sso_sync_log.id IS '主键（自增）';

COMMENT ON COLUMN public.sys_tenant_sso_sync_log.tenant_id IS '租户ID';

COMMENT ON COLUMN public.sys_tenant_sso_sync_log.platform IS '平台';

COMMENT ON COLUMN public.sys_tenant_sso_sync_log.trigger_type IS 'AUTO(定时) / MANUAL(手动)';

COMMENT ON COLUMN public.sys_tenant_sso_sync_log.status IS 'SUCCESS/PARTIAL/FAILED';

COMMENT ON COLUMN public.sys_tenant_sso_sync_log.total_count IS '本次拉取的远端总数';

COMMENT ON COLUMN public.sys_tenant_sso_sync_log.created_count IS '新增本地用户数';

COMMENT ON COLUMN public.sys_tenant_sso_sync_log.updated_count IS '更新本地用户数';

COMMENT ON COLUMN public.sys_tenant_sso_sync_log.failed_count IS '失败/跳过数';

COMMENT ON COLUMN public.sys_tenant_sso_sync_log.error_message IS '失败时的错误信息';

COMMENT ON COLUMN public.sys_tenant_sso_sync_log.cost_ms IS '本次同步耗时毫秒';

COMMENT ON COLUMN public.sys_tenant_sso_sync_log.create_time IS '日志写入时间';

CREATE SEQUENCE public.sys_tenant_sso_sync_log_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;

ALTER SEQUENCE public.sys_tenant_sso_sync_log_id_seq OWNED BY public.sys_tenant_sso_sync_log.id;

CREATE TABLE public.sys_user (
    user_id bigint NOT NULL,
    tenant_id character varying(20) DEFAULT '000000'::character varying,
    dept_id bigint,
    user_name character varying(64) NOT NULL,
    nick_name character varying(64) NOT NULL,
    user_type character varying(10) DEFAULT 'sys_user'::character varying,
    email character varying(50) DEFAULT ''::character varying,
    phonenumber character varying(11) DEFAULT ''::character varying,
    sex character(1) DEFAULT '0'::bpchar,
    avatar bigint,
    password character varying(100) DEFAULT ''::character varying,
    status character(1) DEFAULT '0'::bpchar,
    del_flag character(1) DEFAULT '0'::bpchar,
    login_ip character varying(128) DEFAULT ''::character varying,
    login_date timestamp without time zone,
    create_dept bigint,
    create_by bigint,
    create_time timestamp without time zone,
    update_by bigint,
    update_time timestamp without time zone,
    remark character varying(500) DEFAULT NULL::character varying
);

COMMENT ON TABLE public.sys_user IS '用户信息表';

COMMENT ON COLUMN public.sys_user.user_id IS '用户ID';

COMMENT ON COLUMN public.sys_user.tenant_id IS '租户编号';

COMMENT ON COLUMN public.sys_user.dept_id IS '部门ID';

COMMENT ON COLUMN public.sys_user.user_name IS '用户账号';

COMMENT ON COLUMN public.sys_user.nick_name IS '用户昵称';

COMMENT ON COLUMN public.sys_user.user_type IS '用户类型（sys_user系统用户）';

COMMENT ON COLUMN public.sys_user.email IS '用户邮箱';

COMMENT ON COLUMN public.sys_user.phonenumber IS '手机号码';

COMMENT ON COLUMN public.sys_user.sex IS '用户性别（0男 1女 2未知）';

COMMENT ON COLUMN public.sys_user.avatar IS '头像地址';

COMMENT ON COLUMN public.sys_user.password IS '密码';

COMMENT ON COLUMN public.sys_user.status IS '帐号状态（0正常 1停用）';

COMMENT ON COLUMN public.sys_user.del_flag IS '删除标志（0代表存在 1代表删除）';

COMMENT ON COLUMN public.sys_user.login_ip IS '最后登陆IP';

COMMENT ON COLUMN public.sys_user.login_date IS '最后登陆时间';

COMMENT ON COLUMN public.sys_user.create_dept IS '创建部门';

COMMENT ON COLUMN public.sys_user.create_by IS '创建者';

COMMENT ON COLUMN public.sys_user.create_time IS '创建时间';

COMMENT ON COLUMN public.sys_user.update_by IS '更新者';

COMMENT ON COLUMN public.sys_user.update_time IS '更新时间';

COMMENT ON COLUMN public.sys_user.remark IS '备注';

CREATE TABLE public.sys_user_post (
    user_id bigint NOT NULL,
    post_id bigint NOT NULL
);

COMMENT ON TABLE public.sys_user_post IS '用户与岗位关联表';

COMMENT ON COLUMN public.sys_user_post.user_id IS '用户ID';

COMMENT ON COLUMN public.sys_user_post.post_id IS '岗位ID';

CREATE TABLE public.sys_user_role (
    user_id bigint NOT NULL,
    role_id bigint NOT NULL
);

COMMENT ON TABLE public.sys_user_role IS '用户和角色关联表';

COMMENT ON COLUMN public.sys_user_role.user_id IS '用户ID';

COMMENT ON COLUMN public.sys_user_role.role_id IS '角色ID';

ALTER TABLE ONLY public.sys_tenant_sso_config ALTER COLUMN id SET DEFAULT nextval('public.sys_tenant_sso_config_id_seq'::regclass);

ALTER TABLE ONLY public.sys_tenant_sso_sync_log ALTER COLUMN id SET DEFAULT nextval('public.sys_tenant_sso_sync_log_id_seq'::regclass);

ALTER TABLE ONLY public.sys_social
    ADD CONSTRAINT pk_sys_social PRIMARY KEY (id);

ALTER TABLE ONLY public.sys_tenant
    ADD CONSTRAINT pk_sys_tenant PRIMARY KEY (id);

ALTER TABLE ONLY public.sys_tenant_package
    ADD CONSTRAINT pk_sys_tenant_package PRIMARY KEY (package_id);

ALTER TABLE ONLY public.sys_client
    ADD CONSTRAINT sys_client_pk PRIMARY KEY (id);

ALTER TABLE ONLY public.sys_config
    ADD CONSTRAINT sys_config_pk PRIMARY KEY (config_id);

ALTER TABLE ONLY public.sys_dept
    ADD CONSTRAINT sys_dept_pk PRIMARY KEY (dept_id);

ALTER TABLE ONLY public.sys_dict_data
    ADD CONSTRAINT sys_dict_data_pk PRIMARY KEY (dict_code);

ALTER TABLE ONLY public.sys_dict_type
    ADD CONSTRAINT sys_dict_type_pk PRIMARY KEY (dict_id);

ALTER TABLE ONLY public.sys_logininfor
    ADD CONSTRAINT sys_logininfor_pk PRIMARY KEY (info_id);

ALTER TABLE ONLY public.sys_menu
    ADD CONSTRAINT sys_menu_pk PRIMARY KEY (menu_id);

ALTER TABLE ONLY public.sys_notice
    ADD CONSTRAINT sys_notice_pk PRIMARY KEY (notice_id);

ALTER TABLE ONLY public.sys_oper_log
    ADD CONSTRAINT sys_oper_log_pk PRIMARY KEY (oper_id);

ALTER TABLE ONLY public.sys_oss_config
    ADD CONSTRAINT sys_oss_config_pk PRIMARY KEY (oss_config_id);

ALTER TABLE ONLY public.sys_oss
    ADD CONSTRAINT sys_oss_pk PRIMARY KEY (oss_id);

ALTER TABLE ONLY public.sys_post
    ADD CONSTRAINT sys_post_pk PRIMARY KEY (post_id);

ALTER TABLE ONLY public.sys_role_dept
    ADD CONSTRAINT sys_role_dept_pk PRIMARY KEY (role_id, dept_id);

ALTER TABLE ONLY public.sys_role_menu
    ADD CONSTRAINT sys_role_menu_pk PRIMARY KEY (role_id, menu_id);

ALTER TABLE ONLY public.sys_role
    ADD CONSTRAINT sys_role_pk PRIMARY KEY (role_id);

ALTER TABLE ONLY public.sys_tenant_sso_config
    ADD CONSTRAINT sys_tenant_sso_config_pkey PRIMARY KEY (id);

ALTER TABLE ONLY public.sys_tenant_sso_sync_log
    ADD CONSTRAINT sys_tenant_sso_sync_log_pkey PRIMARY KEY (id);

ALTER TABLE ONLY public.sys_user
    ADD CONSTRAINT sys_user_pk PRIMARY KEY (user_id);

ALTER TABLE ONLY public.sys_user_post
    ADD CONSTRAINT sys_user_post_pk PRIMARY KEY (user_id, post_id);

ALTER TABLE ONLY public.sys_user_role
    ADD CONSTRAINT sys_user_role_pk PRIMARY KEY (user_id, role_id);

ALTER TABLE ONLY public.sys_tenant
    ADD CONSTRAINT uk_tenant_code UNIQUE (tenant_code);

ALTER TABLE ONLY public.sys_tenant_sso_config
    ADD CONSTRAINT uk_tenant_platform UNIQUE (tenant_id, platform);

CREATE INDEX idx_sys_dept_sso ON public.sys_dept USING btree (sso_source, sso_external_id);

CREATE INDEX idx_sys_logininfor_lt ON public.sys_logininfor USING btree (login_time);

CREATE INDEX idx_sys_logininfor_s ON public.sys_logininfor USING btree (status);

CREATE INDEX idx_sys_oper_log_bt ON public.sys_oper_log USING btree (business_type);

CREATE INDEX idx_sys_oper_log_ot ON public.sys_oper_log USING btree (oper_time);

CREATE INDEX idx_sys_oper_log_s ON public.sys_oper_log USING btree (status);

CREATE INDEX idx_sys_oss_file_hash ON public.sys_oss USING btree (file_hash);

CREATE INDEX idx_sys_tenant_sso_config_tenant ON public.sys_tenant_sso_config USING btree (tenant_id);

CREATE INDEX idx_sys_tenant_sso_sync_log_tenant_time ON public.sys_tenant_sso_sync_log USING btree (tenant_id, create_time);

CREATE UNIQUE INDEX sys_dict_type_index1 ON public.sys_dict_type USING btree (tenant_id, dict_type);

COMMENT ON COLUMN public.sys_tenant_sso_sync_log.create_dept IS '创建部门';

COMMENT ON COLUMN public.sys_tenant_sso_sync_log.create_by IS '创建者';

COMMENT ON COLUMN public.sys_tenant_sso_sync_log.update_by IS '更新者';

COMMENT ON COLUMN public.sys_tenant_sso_sync_log.update_time IS '更新时间';
