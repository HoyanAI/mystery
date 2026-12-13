-- 神访 B5：问卷后端（项目、问卷、版本、模块、题目）与后台菜单
-- 依据：docs/plans/2026-12-13-神访整体开发规划.md 第 8 节 B5

CREATE TABLE gs_project (
    project_id    bigint                 NOT NULL,
    tenant_id     character varying(20)  DEFAULT '000000'::character varying,
    project_name  character varying(100) NOT NULL,
    contract_info character varying(500),
    status        character(1)           DEFAULT '0'::bpchar NOT NULL,
    remark        character varying(500),
    del_flag      character(1)           DEFAULT '0'::bpchar,
    create_dept   bigint,
    create_by     bigint,
    create_time   timestamp without time zone,
    update_by     bigint,
    update_time   timestamp without time zone,
    CONSTRAINT pk_gs_project PRIMARY KEY (project_id)
);
CREATE INDEX idx_gs_project_status ON gs_project (tenant_id, status);

COMMENT ON TABLE gs_project IS '神访项目（租户级）';
COMMENT ON COLUMN gs_project.project_id IS '项目编号';
COMMENT ON COLUMN gs_project.tenant_id IS '租户编号';
COMMENT ON COLUMN gs_project.project_name IS '项目名称';
COMMENT ON COLUMN gs_project.contract_info IS '合同信息';
COMMENT ON COLUMN gs_project.status IS '状态：0 进行中，1 已归档';
COMMENT ON COLUMN gs_project.remark IS '备注';
COMMENT ON COLUMN gs_project.del_flag IS '删除标志：0 存在，1 已删除';
COMMENT ON COLUMN gs_project.create_dept IS '创建部门';
COMMENT ON COLUMN gs_project.create_by IS '创建者';
COMMENT ON COLUMN gs_project.create_time IS '创建时间';
COMMENT ON COLUMN gs_project.update_by IS '更新者';
COMMENT ON COLUMN gs_project.update_time IS '更新时间';

CREATE TABLE gs_questionnaire (
    questionnaire_id   bigint                 NOT NULL,
    tenant_id          character varying(20)  DEFAULT '000000'::character varying,
    project_id         bigint                 NOT NULL,
    questionnaire_name character varying(100) NOT NULL,
    score_mode         character varying(20)  DEFAULT 'pass_rate'::character varying NOT NULL,
    draft_schema       jsonb,
    draft_hash         character varying(64),
    trial_hash         character varying(64),
    latest_version_no  integer                DEFAULT 0 NOT NULL,
    status             character(1)           DEFAULT '0'::bpchar NOT NULL,
    del_flag           character(1)           DEFAULT '0'::bpchar,
    create_dept        bigint,
    create_by          bigint,
    create_time        timestamp without time zone,
    update_by          bigint,
    update_time        timestamp without time zone,
    CONSTRAINT pk_gs_questionnaire PRIMARY KEY (questionnaire_id)
);
CREATE INDEX idx_gs_questionnaire_project ON gs_questionnaire (tenant_id, project_id);

COMMENT ON TABLE gs_questionnaire IS '神访问卷（租户级），草稿存在本表，发布后生成版本';
COMMENT ON COLUMN gs_questionnaire.questionnaire_id IS '问卷编号';
COMMENT ON COLUMN gs_questionnaire.tenant_id IS '租户编号';
COMMENT ON COLUMN gs_questionnaire.project_id IS '所属项目';
COMMENT ON COLUMN gs_questionnaire.questionnaire_name IS '问卷名称';
COMMENT ON COLUMN gs_questionnaire.score_mode IS '计分模式：pass_rate 得分率，weighted 加权';
COMMENT ON COLUMN gs_questionnaire.draft_schema IS '草稿结构（form-create 规则数组）';
COMMENT ON COLUMN gs_questionnaire.draft_hash IS '草稿内容哈希（SHA-256）';
COMMENT ON COLUMN gs_questionnaire.trial_hash IS '最近一次试填通过时的草稿哈希，与草稿哈希一致才算试填通过';
COMMENT ON COLUMN gs_questionnaire.latest_version_no IS '最近发布的版本号，0 表示从未发布';
COMMENT ON COLUMN gs_questionnaire.status IS '状态：0 启用，1 停用';
COMMENT ON COLUMN gs_questionnaire.del_flag IS '删除标志：0 存在，1 已删除';
COMMENT ON COLUMN gs_questionnaire.create_dept IS '创建部门';
COMMENT ON COLUMN gs_questionnaire.create_by IS '创建者';
COMMENT ON COLUMN gs_questionnaire.create_time IS '创建时间';
COMMENT ON COLUMN gs_questionnaire.update_by IS '更新者';
COMMENT ON COLUMN gs_questionnaire.update_time IS '更新时间';

CREATE TABLE gs_questionnaire_version (
    version_id       bigint                NOT NULL,
    tenant_id        character varying(20) DEFAULT '000000'::character varying,
    questionnaire_id bigint                NOT NULL,
    version_no       integer               NOT NULL,
    score_mode       character varying(20) NOT NULL,
    render_schema    jsonb                 NOT NULL,
    status           character(1)          DEFAULT '0'::bpchar NOT NULL,
    published_by     bigint,
    published_time   timestamp without time zone,
    create_dept      bigint,
    create_by        bigint,
    create_time      timestamp without time zone,
    update_by        bigint,
    update_time      timestamp without time zone,
    CONSTRAINT pk_gs_questionnaire_version PRIMARY KEY (version_id)
);
CREATE UNIQUE INDEX uk_gs_questionnaire_version_no ON gs_questionnaire_version (questionnaire_id, version_no);

COMMENT ON TABLE gs_questionnaire_version IS '神访问卷版本（租户级），发布后不可改，只能停用';
COMMENT ON COLUMN gs_questionnaire_version.version_id IS '版本编号';
COMMENT ON COLUMN gs_questionnaire_version.tenant_id IS '租户编号';
COMMENT ON COLUMN gs_questionnaire_version.questionnaire_id IS '问卷编号';
COMMENT ON COLUMN gs_questionnaire_version.version_no IS '版本号，问卷内从 1 递增';
COMMENT ON COLUMN gs_questionnaire_version.score_mode IS '发布时的计分模式';
COMMENT ON COLUMN gs_questionnaire_version.render_schema IS '发布时的原始渲染结构';
COMMENT ON COLUMN gs_questionnaire_version.status IS '状态：0 可用，1 停用';
COMMENT ON COLUMN gs_questionnaire_version.published_by IS '发布人';
COMMENT ON COLUMN gs_questionnaire_version.published_time IS '发布时间';
COMMENT ON COLUMN gs_questionnaire_version.create_dept IS '创建部门';
COMMENT ON COLUMN gs_questionnaire_version.create_by IS '创建者';
COMMENT ON COLUMN gs_questionnaire_version.create_time IS '创建时间';
COMMENT ON COLUMN gs_questionnaire_version.update_by IS '更新者';
COMMENT ON COLUMN gs_questionnaire_version.update_time IS '更新时间';

CREATE TABLE gs_q_module (
    module_id   bigint                 NOT NULL,
    tenant_id   character varying(20)  DEFAULT '000000'::character varying,
    version_id  bigint                 NOT NULL,
    module_key  character varying(64)  NOT NULL,
    title       character varying(200),
    sort        integer                NOT NULL,
    create_dept bigint,
    create_by   bigint,
    create_time timestamp without time zone,
    update_by   bigint,
    update_time timestamp without time zone,
    CONSTRAINT pk_gs_q_module PRIMARY KEY (module_id)
);
CREATE UNIQUE INDEX uk_gs_q_module_key ON gs_q_module (version_id, module_key);

COMMENT ON TABLE gs_q_module IS '神访问卷版本的模块（题目表，发布时生成）';
COMMENT ON COLUMN gs_q_module.module_id IS '模块编号';
COMMENT ON COLUMN gs_q_module.tenant_id IS '租户编号';
COMMENT ON COLUMN gs_q_module.version_id IS '版本编号';
COMMENT ON COLUMN gs_q_module.module_key IS '模块固定标识（m_ 开头）';
COMMENT ON COLUMN gs_q_module.title IS '模块标题';
COMMENT ON COLUMN gs_q_module.sort IS '顺序，从 1 起';
COMMENT ON COLUMN gs_q_module.create_dept IS '创建部门';
COMMENT ON COLUMN gs_q_module.create_by IS '创建者';
COMMENT ON COLUMN gs_q_module.create_time IS '创建时间';
COMMENT ON COLUMN gs_q_module.update_by IS '更新者';
COMMENT ON COLUMN gs_q_module.update_time IS '更新时间';

CREATE TABLE gs_q_question (
    question_id         bigint                NOT NULL,
    tenant_id           character varying(20) DEFAULT '000000'::character varying,
    version_id          bigint                NOT NULL,
    module_id           bigint                NOT NULL,
    question_key        character varying(64) NOT NULL,
    kind                character varying(20) NOT NULL,
    title               text,
    sort                integer               NOT NULL,
    score               numeric(10, 2)        DEFAULT 0 NOT NULL,
    weight              numeric(10, 2)        DEFAULT 1 NOT NULL,
    required            boolean               DEFAULT false NOT NULL,
    score_source        character varying(10),
    hidden_from_visitor boolean               DEFAULT false NOT NULL,
    hidden_from_client  boolean               DEFAULT false NOT NULL,
    transcribe          boolean               DEFAULT false NOT NULL,
    options             jsonb,
    jumps               jsonb,
    extra               jsonb,
    create_dept         bigint,
    create_by           bigint,
    create_time         timestamp without time zone,
    update_by           bigint,
    update_time         timestamp without time zone,
    CONSTRAINT pk_gs_q_question PRIMARY KEY (question_id)
);
CREATE UNIQUE INDEX uk_gs_q_question_key ON gs_q_question (version_id, question_key);
CREATE INDEX idx_gs_q_question_sort ON gs_q_question (version_id, sort);
CREATE INDEX idx_gs_q_question_module ON gs_q_question (module_id);

COMMENT ON TABLE gs_q_question IS '神访问卷版本的题目（题目表，发布时生成，给计分、审核、报告用）';
COMMENT ON COLUMN gs_q_question.question_id IS '题目编号';
COMMENT ON COLUMN gs_q_question.tenant_id IS '租户编号';
COMMENT ON COLUMN gs_q_question.version_id IS '版本编号';
COMMENT ON COLUMN gs_q_question.module_id IS '所属模块';
COMMENT ON COLUMN gs_q_question.question_key IS '题目固定标识（q_ 开头），作答按它存储';
COMMENT ON COLUMN gs_q_question.kind IS '题型：single、multi、text、textarea、number、rating、date、time、image、audio、video、document';
COMMENT ON COLUMN gs_q_question.title IS '题目标题';
COMMENT ON COLUMN gs_q_question.sort IS '全局序号，从 1 起';
COMMENT ON COLUMN gs_q_question.score IS '满分，0 表示不计分';
COMMENT ON COLUMN gs_q_question.weight IS '加权系数';
COMMENT ON COLUMN gs_q_question.required IS '是否必答';
COMMENT ON COLUMN gs_q_question.score_source IS '评分来源：visitor 访问员作答，ai AI 判定，ck CK 判定';
COMMENT ON COLUMN gs_q_question.hidden_from_visitor IS '对访问员隐藏';
COMMENT ON COLUMN gs_q_question.hidden_from_client IS '对客户隐藏';
COMMENT ON COLUMN gs_q_question.transcribe IS '是否转写（音频、视频题）';
COMMENT ON COLUMN gs_q_question.options IS '选项数组 [{label, value, score}]';
COMMENT ON COLUMN gs_q_question.jumps IS '跳转规则 {选项值: 目标题标识}';
COMMENT ON COLUMN gs_q_question.extra IS '其他属性：maxRating、attachmentFormats、min、max、precision';
COMMENT ON COLUMN gs_q_question.create_dept IS '创建部门';
COMMENT ON COLUMN gs_q_question.create_by IS '创建者';
COMMENT ON COLUMN gs_q_question.create_time IS '创建时间';
COMMENT ON COLUMN gs_q_question.update_by IS '更新者';
COMMENT ON COLUMN gs_q_question.update_time IS '更新时间';

-- 菜单：不放进任何租户套餐，只有超级管理员和被授权的内部员工可见
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (23000, '问卷', 0, 23, 'gs-questionnaire', NULL, '', '1', '0', 'M', '0', '0', '', 'form', 103, 1, now(), NULL, NULL, '神访问卷目录') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (23020, '项目', 23000, 1, 'project', 'gs/project/index', '', '1', '0', 'C', '0', '0', 'gs:project:list', 'list', 103, 1, now(), NULL, NULL, '项目菜单') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (23021, '项目查询', 23020, 1, '', '', '', '1', '0', 'F', '0', '0', 'gs:project:query', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (23022, '项目新增', 23020, 2, '', '', '', '1', '0', 'F', '0', '0', 'gs:project:add', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (23023, '项目修改', 23020, 3, '', '', '', '1', '0', 'F', '0', '0', 'gs:project:edit', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (23024, '项目删除', 23020, 4, '', '', '', '1', '0', 'F', '0', '0', 'gs:project:remove', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (23040, '问卷', 23000, 2, 'questionnaire', 'gs/questionnaire/index', '', '1', '0', 'C', '0', '0', 'gs:questionnaire:list', 'documentation', 103, 1, now(), NULL, NULL, '问卷菜单') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (23041, '问卷查询', 23040, 1, '', '', '', '1', '0', 'F', '0', '0', 'gs:questionnaire:query', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (23042, '问卷新增', 23040, 2, '', '', '', '1', '0', 'F', '0', '0', 'gs:questionnaire:add', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (23043, '问卷修改', 23040, 3, '', '', '', '1', '0', 'F', '0', '0', 'gs:questionnaire:edit', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (23044, '问卷发布', 23040, 4, '', '', '', '1', '0', 'F', '0', '0', 'gs:questionnaire:publish', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (23045, '问卷删除', 23040, 5, '', '', '', '1', '0', 'F', '0', '0', 'gs:questionnaire:remove', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
