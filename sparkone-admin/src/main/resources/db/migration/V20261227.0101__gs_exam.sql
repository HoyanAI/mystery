-- 访问员考试：试卷、版本、培训材料、考试记录。方案见 docs/mystery/09-访问员考试方案.md

CREATE TABLE gs_exam_paper (
    paper_id bigint NOT NULL,
    scope character varying(10) NOT NULL,
    project_id bigint,
    paper_name character varying(100) NOT NULL,
    draft_questions jsonb DEFAULT '[]'::jsonb NOT NULL,
    draft_materials jsonb DEFAULT '[]'::jsonb NOT NULL,
    pass_rate integer DEFAULT 100 NOT NULL,
    max_attempts integer DEFAULT 0 NOT NULL,
    reuse_passed boolean DEFAULT false NOT NULL,
    draft_hash character varying(64),
    latest_version_no integer DEFAULT 0 NOT NULL,
    status character(1) DEFAULT '0'::bpchar NOT NULL,
    del_flag character(1) DEFAULT '0'::bpchar,
    tenant_id   character varying(20)  DEFAULT '000000'::character varying,
    create_dept bigint,
    create_by   bigint,
    create_time timestamp without time zone,
    update_by   bigint,
    update_time timestamp without time zone,
    CONSTRAINT pk_gs_exam_paper PRIMARY KEY (paper_id)
);
COMMENT ON TABLE gs_exam_paper IS '神访考试试卷（草稿所在）。通识试卷固定一份，存默认租户 000000；项目试卷存品牌租户';
COMMENT ON COLUMN gs_exam_paper.paper_id IS '试卷编号';
COMMENT ON COLUMN gs_exam_paper.scope IS '归属：global 平台通识考试，project 项目考试';
COMMENT ON COLUMN gs_exam_paper.project_id IS '项目编号，通识考试为空';
COMMENT ON COLUMN gs_exam_paper.paper_name IS '试卷名称';
COMMENT ON COLUMN gs_exam_paper.draft_questions IS '草稿题目，含正确答案与解析，不得原样下发给访问员';
COMMENT ON COLUMN gs_exam_paper.draft_materials IS '草稿培训材料编号，按展示顺序';
COMMENT ON COLUMN gs_exam_paper.pass_rate IS '及格线，得分占满分的百分比，100 表示必须全对';
COMMENT ON COLUMN gs_exam_paper.max_attempts IS '最多可考次数，0 表示不限';
COMMENT ON COLUMN gs_exam_paper.reuse_passed IS '同版本通过后，本项目后续轮次是否免考';
COMMENT ON COLUMN gs_exam_paper.draft_hash IS '草稿内容哈希，用于发布时的并发检查';
COMMENT ON COLUMN gs_exam_paper.latest_version_no IS '最近发布的版本号，0 表示从未发布';
COMMENT ON COLUMN gs_exam_paper.status IS '状态：0 启用，1 停用';
COMMENT ON COLUMN gs_exam_paper.del_flag IS '删除标志：0 存在，1 删除';
COMMENT ON COLUMN gs_exam_paper.tenant_id IS '租户编号';
COMMENT ON COLUMN gs_exam_paper.create_dept IS '创建部门';
COMMENT ON COLUMN gs_exam_paper.create_by IS '创建人';
COMMENT ON COLUMN gs_exam_paper.create_time IS '创建时间';
COMMENT ON COLUMN gs_exam_paper.update_by IS '更新人';
COMMENT ON COLUMN gs_exam_paper.update_time IS '更新时间';

CREATE TABLE gs_exam_paper_version (
    version_id bigint NOT NULL,
    paper_id bigint NOT NULL,
    version_no integer NOT NULL,
    questions jsonb NOT NULL,
    materials jsonb DEFAULT '[]'::jsonb NOT NULL,
    pass_rate integer NOT NULL,
    max_attempts integer NOT NULL,
    content_hash character varying(64) NOT NULL,
    published_by bigint,
    published_time timestamp without time zone,
    tenant_id   character varying(20)  DEFAULT '000000'::character varying,
    create_dept bigint,
    create_by   bigint,
    create_time timestamp without time zone,
    update_by   bigint,
    update_time timestamp without time zone,
    CONSTRAINT pk_gs_exam_paper_version PRIMARY KEY (version_id)
);
COMMENT ON TABLE gs_exam_paper_version IS '神访考试试卷版本，发布后不可修改';
COMMENT ON COLUMN gs_exam_paper_version.version_id IS '版本编号';
COMMENT ON COLUMN gs_exam_paper_version.paper_id IS '试卷编号';
COMMENT ON COLUMN gs_exam_paper_version.version_no IS '版本号';
COMMENT ON COLUMN gs_exam_paper_version.questions IS '题目快照，含正确答案与解析，不得原样下发给访问员';
COMMENT ON COLUMN gs_exam_paper_version.materials IS '培训材料编号快照，按展示顺序';
COMMENT ON COLUMN gs_exam_paper_version.pass_rate IS '及格线百分比';
COMMENT ON COLUMN gs_exam_paper_version.max_attempts IS '最多可考次数，0 表示不限';
COMMENT ON COLUMN gs_exam_paper_version.content_hash IS '发布时的草稿哈希，用于判断草稿是否有未发布的修改';
COMMENT ON COLUMN gs_exam_paper_version.published_by IS '发布人';
COMMENT ON COLUMN gs_exam_paper_version.published_time IS '发布时间';
COMMENT ON COLUMN gs_exam_paper_version.tenant_id IS '租户编号';
COMMENT ON COLUMN gs_exam_paper_version.create_dept IS '创建部门';
COMMENT ON COLUMN gs_exam_paper_version.create_by IS '创建人';
COMMENT ON COLUMN gs_exam_paper_version.create_time IS '创建时间';
COMMENT ON COLUMN gs_exam_paper_version.update_by IS '更新人';
COMMENT ON COLUMN gs_exam_paper_version.update_time IS '更新时间';

CREATE TABLE gs_exam_material (
    material_id bigint NOT NULL,
    paper_id bigint NOT NULL,
    title character varying(100) NOT NULL,
    kind character varying(10) NOT NULL,
    file_name character varying(255) NOT NULL,
    content_type character varying(100) NOT NULL,
    file_size bigint NOT NULL,
    part_size integer NOT NULL,
    part_count integer NOT NULL,
    object_key character varying(500) NOT NULL,
    upload_id character varying(500),
    store character varying(10) NOT NULL,
    status character varying(20) DEFAULT 'uploading' NOT NULL,
    tenant_id   character varying(20)  DEFAULT '000000'::character varying,
    create_dept bigint,
    create_by   bigint,
    create_time timestamp without time zone,
    update_by   bigint,
    update_time timestamp without time zone,
    CONSTRAINT pk_gs_exam_material PRIMARY KEY (material_id)
);
COMMENT ON TABLE gs_exam_material IS '神访考试培训材料（PDF 或视频）';
COMMENT ON COLUMN gs_exam_material.material_id IS '材料编号';
COMMENT ON COLUMN gs_exam_material.paper_id IS '试卷编号';
COMMENT ON COLUMN gs_exam_material.title IS '标题';
COMMENT ON COLUMN gs_exam_material.kind IS '类型：pdf、video';
COMMENT ON COLUMN gs_exam_material.file_name IS '原文件名，只用于展示';
COMMENT ON COLUMN gs_exam_material.content_type IS '内容类型';
COMMENT ON COLUMN gs_exam_material.file_size IS '文件大小（字节）';
COMMENT ON COLUMN gs_exam_material.part_size IS '分片大小（字节）';
COMMENT ON COLUMN gs_exam_material.part_count IS '分片数';
COMMENT ON COLUMN gs_exam_material.object_key IS '对象键';
COMMENT ON COLUMN gs_exam_material.upload_id IS '分片上传编号';
COMMENT ON COLUMN gs_exam_material.store IS '存储：s3、local';
COMMENT ON COLUMN gs_exam_material.status IS '状态：uploading 上传中，saved 已保存，invalid 文件不合格';
COMMENT ON COLUMN gs_exam_material.tenant_id IS '租户编号';
COMMENT ON COLUMN gs_exam_material.create_dept IS '创建部门';
COMMENT ON COLUMN gs_exam_material.create_by IS '创建人';
COMMENT ON COLUMN gs_exam_material.create_time IS '创建时间';
COMMENT ON COLUMN gs_exam_material.update_by IS '更新人';
COMMENT ON COLUMN gs_exam_material.update_time IS '更新时间';

CREATE TABLE gs_exam_attempt (
    attempt_id bigint NOT NULL,
    paper_id bigint NOT NULL,
    version_id bigint NOT NULL,
    visitor_id bigint NOT NULL,
    round_id bigint,
    attempt_no integer NOT NULL,
    status character varying(10) DEFAULT 'doing' NOT NULL,
    answers jsonb,
    wrong_keys jsonb,
    score integer,
    total_score integer,
    passed boolean DEFAULT false NOT NULL,
    start_time timestamp without time zone NOT NULL,
    submit_time timestamp without time zone,
    tenant_id   character varying(20)  DEFAULT '000000'::character varying,
    create_dept bigint,
    create_by   bigint,
    create_time timestamp without time zone,
    update_by   bigint,
    update_time timestamp without time zone,
    CONSTRAINT pk_gs_exam_attempt PRIMARY KEY (attempt_id)
);
COMMENT ON TABLE gs_exam_attempt IS '神访考试记录（交叉数据：带租户与访问员；通识考试的租户为 000000）';
COMMENT ON COLUMN gs_exam_attempt.attempt_id IS '考试记录编号';
COMMENT ON COLUMN gs_exam_attempt.paper_id IS '试卷编号';
COMMENT ON COLUMN gs_exam_attempt.version_id IS '开考时的试卷版本，判分以它为准';
COMMENT ON COLUMN gs_exam_attempt.visitor_id IS '访问员编号';
COMMENT ON COLUMN gs_exam_attempt.round_id IS '轮次编号，通识考试为空';
COMMENT ON COLUMN gs_exam_attempt.attempt_no IS '第几次考试，从 1 起';
COMMENT ON COLUMN gs_exam_attempt.status IS '状态：doing 考试中，submitted 已交卷';
COMMENT ON COLUMN gs_exam_attempt.answers IS '作答，题目标识对应所选选项值数组';
COMMENT ON COLUMN gs_exam_attempt.wrong_keys IS '答错的题目标识';
COMMENT ON COLUMN gs_exam_attempt.score IS '得分';
COMMENT ON COLUMN gs_exam_attempt.total_score IS '满分';
COMMENT ON COLUMN gs_exam_attempt.passed IS '是否通过';
COMMENT ON COLUMN gs_exam_attempt.start_time IS '开考时间';
COMMENT ON COLUMN gs_exam_attempt.submit_time IS '交卷时间';
COMMENT ON COLUMN gs_exam_attempt.tenant_id IS '租户编号';
COMMENT ON COLUMN gs_exam_attempt.create_dept IS '创建部门';
COMMENT ON COLUMN gs_exam_attempt.create_by IS '创建人';
COMMENT ON COLUMN gs_exam_attempt.create_time IS '创建时间';
COMMENT ON COLUMN gs_exam_attempt.update_by IS '更新人';
COMMENT ON COLUMN gs_exam_attempt.update_time IS '更新时间';

-- 归属与项目编号必须对应；通识试卷全平台只有一份
ALTER TABLE gs_exam_paper ADD CONSTRAINT ck_gs_exam_paper_scope
    CHECK ((scope = 'global' AND project_id IS NULL) OR (scope = 'project' AND project_id IS NOT NULL));
CREATE UNIQUE INDEX uk_gs_exam_paper_global ON gs_exam_paper (scope) WHERE scope = 'global' AND del_flag = '0';
CREATE INDEX idx_gs_exam_paper_project ON gs_exam_paper (tenant_id, project_id);
CREATE UNIQUE INDEX uk_gs_exam_paper_version_no ON gs_exam_paper_version (paper_id, version_no);
CREATE INDEX idx_gs_exam_material_paper ON gs_exam_material (tenant_id, paper_id);
-- 同一人在同一试卷、同一轮次里次数不重复，且同时只能有一次在考
CREATE UNIQUE INDEX uk_gs_exam_attempt_no ON gs_exam_attempt (tenant_id, paper_id, visitor_id, COALESCE(round_id, 0), attempt_no);
CREATE UNIQUE INDEX uk_gs_exam_attempt_doing ON gs_exam_attempt (tenant_id, paper_id, visitor_id, COALESCE(round_id, 0)) WHERE status = 'doing';
CREATE INDEX idx_gs_exam_attempt_visitor ON gs_exam_attempt (visitor_id, status);

-- 轮次锁定的试卷版本；为空时准入仍由前台手工标记
ALTER TABLE gs_round ADD COLUMN exam_version_id bigint;
COMMENT ON COLUMN gs_round.exam_version_id IS '本轮考试的试卷版本，空表示没有配置考试';

ALTER TABLE gs_visitor ADD COLUMN exam_passed_time timestamp without time zone,
                       ADD COLUMN exam_version_id bigint;
COMMENT ON COLUMN gs_visitor.exam_passed_time IS '通识考试通过时间，空表示未通过';
COMMENT ON COLUMN gs_visitor.exam_version_id IS '通识考试通过时的试卷版本';

-- 通识试卷固定一份，内部员工只维护内容、不新建
INSERT INTO gs_exam_paper (paper_id, scope, paper_name, tenant_id, create_time)
VALUES (1, 'global', '访问员通识考试', '000000', now()) ON CONFLICT (paper_id) DO NOTHING;

-- 项目考试的按钮权限，挂在“项目”页面下。通识考试的页面菜单随页面一起加
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (23025, '项目考试查询', 23020, 5, '', '', '', '1', '0', 'F', '0', '0', 'gs:exam:list', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (23026, '项目考试维护', 23020, 6, '', '', '', '1', '0', 'F', '0', '0', 'gs:exam:edit', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
INSERT INTO public.sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query_param, is_frame, is_cache, menu_type, visible, status, perms, icon, create_dept, create_by, create_time, update_by, update_time, remark) VALUES (23027, '项目考试发布', 23020, 7, '', '', '', '1', '0', 'F', '0', '0', 'gs:exam:publish', '#', 103, 1, now(), NULL, NULL, '') ON CONFLICT (menu_id) DO NOTHING;
