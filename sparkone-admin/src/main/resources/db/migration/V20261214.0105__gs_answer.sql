-- 神访 B9：答卷、作答、附件（都是交叉数据：带租户与访问员）
-- 依据：docs/plans/2026-12-13-神访整体开发规划.md 第 8 节 B9

CREATE TABLE gs_answer_sheet (
    sheet_id          bigint                 NOT NULL,
    task_id           bigint                 NOT NULL,
    visitor_id        bigint                 NOT NULL,
    version_id        bigint                 NOT NULL,
    status            character varying(20)  DEFAULT 'draft'::character varying NOT NULL,
    submit_count      integer                DEFAULT 0 NOT NULL,
    first_submit_time timestamp without time zone,
    last_submit_time  timestamp without time zone,
    return_reason     character varying(500),
    current_module    character varying(64),
    tenant_id   character varying(20)  DEFAULT '000000'::character varying,
    create_dept bigint,
    create_by   bigint,
    create_time timestamp without time zone,
    update_by   bigint,
    update_time timestamp without time zone,
    CONSTRAINT pk_gs_answer_sheet PRIMARY KEY (sheet_id)
);
-- 撤回后原访问员的答卷留存，新承接人另起一份
CREATE UNIQUE INDEX uk_gs_answer_sheet ON gs_answer_sheet (tenant_id, task_id, visitor_id);
CREATE INDEX idx_gs_answer_sheet_visitor ON gs_answer_sheet (visitor_id, status);
COMMENT ON TABLE gs_answer_sheet IS '神访答卷（交叉数据：带租户与访问员）';
COMMENT ON COLUMN gs_answer_sheet.sheet_id IS '答卷编号';
COMMENT ON COLUMN gs_answer_sheet.task_id IS '任务编号';
COMMENT ON COLUMN gs_answer_sheet.visitor_id IS '访问员编号';
COMMENT ON COLUMN gs_answer_sheet.version_id IS '问卷版本';
COMMENT ON COLUMN gs_answer_sheet.status IS '状态：draft 草稿，submitted 已提交，returned 已退回待补正';
COMMENT ON COLUMN gs_answer_sheet.submit_count IS '提交次数';
COMMENT ON COLUMN gs_answer_sheet.first_submit_time IS '首次提交时间';
COMMENT ON COLUMN gs_answer_sheet.last_submit_time IS '最近提交时间';
COMMENT ON COLUMN gs_answer_sheet.return_reason IS '退回原因';
COMMENT ON COLUMN gs_answer_sheet.current_module IS '续填回到的模块标识';
COMMENT ON COLUMN gs_answer_sheet.tenant_id IS '租户编号';
COMMENT ON COLUMN gs_answer_sheet.create_dept IS '创建部门';
COMMENT ON COLUMN gs_answer_sheet.create_by IS '创建者';
COMMENT ON COLUMN gs_answer_sheet.create_time IS '创建时间';
COMMENT ON COLUMN gs_answer_sheet.update_by IS '更新者';
COMMENT ON COLUMN gs_answer_sheet.update_time IS '更新时间';

CREATE TABLE gs_answer_item (
    item_id     bigint                 NOT NULL,
    sheet_id    bigint                 NOT NULL,
    task_id     bigint                 NOT NULL,
    question_key character varying(64) NOT NULL,
    layer       character varying(20)  DEFAULT 'visitor'::character varying NOT NULL,
    value       jsonb                  NOT NULL,
    client_time bigint,
    operator    bigint,
    tenant_id   character varying(20)  DEFAULT '000000'::character varying,
    create_dept bigint,
    create_by   bigint,
    create_time timestamp without time zone,
    update_by   bigint,
    update_time timestamp without time zone,
    CONSTRAINT pk_gs_answer_item PRIMARY KEY (item_id)
);
CREATE UNIQUE INDEX uk_gs_answer_item ON gs_answer_item (sheet_id, question_key, layer);
CREATE INDEX idx_gs_answer_item_task ON gs_answer_item (tenant_id, task_id);
COMMENT ON TABLE gs_answer_item IS '神访作答（按层：visitor 访问员、ai、ck、appeal）';
COMMENT ON COLUMN gs_answer_item.item_id IS '作答编号';
COMMENT ON COLUMN gs_answer_item.sheet_id IS '答卷编号';
COMMENT ON COLUMN gs_answer_item.task_id IS '任务编号';
COMMENT ON COLUMN gs_answer_item.question_key IS '题目标识';
COMMENT ON COLUMN gs_answer_item.layer IS '作答层：visitor、ai、ck、appeal';
COMMENT ON COLUMN gs_answer_item.value IS '作答值（JSON；清空时为 JSON null）';
COMMENT ON COLUMN gs_answer_item.client_time IS '客户端修改时间（毫秒时间戳），离线补传时旧的不覆盖新的';
COMMENT ON COLUMN gs_answer_item.operator IS '操作人（访问员层为访问员编号）';
COMMENT ON COLUMN gs_answer_item.tenant_id IS '租户编号';
COMMENT ON COLUMN gs_answer_item.create_dept IS '创建部门';
COMMENT ON COLUMN gs_answer_item.create_by IS '创建者';
COMMENT ON COLUMN gs_answer_item.create_time IS '创建时间';
COMMENT ON COLUMN gs_answer_item.update_by IS '更新者';
COMMENT ON COLUMN gs_answer_item.update_time IS '更新时间';

CREATE TABLE gs_attachment (
    attachment_id bigint                 NOT NULL,
    sheet_id      bigint                 NOT NULL,
    task_id       bigint                 NOT NULL,
    visitor_id    bigint                 NOT NULL,
    question_key  character varying(64)  NOT NULL,
    file_name     character varying(255) NOT NULL,
    content_type  character varying(100) NOT NULL,
    file_size     bigint                 NOT NULL,
    part_size     integer                NOT NULL,
    part_count    integer                NOT NULL,
    object_key    character varying(500) NOT NULL,
    upload_id     character varying(500),
    store         character varying(10)  NOT NULL,
    status        character varying(20)  DEFAULT 'uploading'::character varying NOT NULL,
    saved_time    timestamp without time zone,
    tenant_id   character varying(20)  DEFAULT '000000'::character varying,
    create_dept bigint,
    create_by   bigint,
    create_time timestamp without time zone,
    update_by   bigint,
    update_time timestamp without time zone,
    CONSTRAINT pk_gs_attachment PRIMARY KEY (attachment_id)
);
CREATE INDEX idx_gs_attachment_sheet ON gs_attachment (tenant_id, sheet_id, question_key);
CREATE INDEX idx_gs_attachment_visitor ON gs_attachment (visitor_id, status);
COMMENT ON TABLE gs_attachment IS '神访附件（交叉数据：带租户与访问员）';
COMMENT ON COLUMN gs_attachment.attachment_id IS '附件编号';
COMMENT ON COLUMN gs_attachment.sheet_id IS '答卷编号';
COMMENT ON COLUMN gs_attachment.task_id IS '任务编号';
COMMENT ON COLUMN gs_attachment.visitor_id IS '访问员编号';
COMMENT ON COLUMN gs_attachment.question_key IS '题目标识';
COMMENT ON COLUMN gs_attachment.file_name IS '原始文件名（仅展示，不参与存储路径）';
COMMENT ON COLUMN gs_attachment.content_type IS '内容类型';
COMMENT ON COLUMN gs_attachment.file_size IS '文件大小（字节）';
COMMENT ON COLUMN gs_attachment.part_size IS '分片大小（字节）';
COMMENT ON COLUMN gs_attachment.part_count IS '分片数';
COMMENT ON COLUMN gs_attachment.object_key IS '对象键';
COMMENT ON COLUMN gs_attachment.upload_id IS '分片上传编号';
COMMENT ON COLUMN gs_attachment.store IS '存储：s3、local';
COMMENT ON COLUMN gs_attachment.status IS '状态：uploading 上传中，saved 已保存，cleared 已清除';
COMMENT ON COLUMN gs_attachment.saved_time IS '保存时间';
COMMENT ON COLUMN gs_attachment.tenant_id IS '租户编号';
COMMENT ON COLUMN gs_attachment.create_dept IS '创建部门';
COMMENT ON COLUMN gs_attachment.create_by IS '创建者';
COMMENT ON COLUMN gs_attachment.create_time IS '创建时间';
COMMENT ON COLUMN gs_attachment.update_by IS '更新者';
COMMENT ON COLUMN gs_attachment.update_time IS '更新时间';
