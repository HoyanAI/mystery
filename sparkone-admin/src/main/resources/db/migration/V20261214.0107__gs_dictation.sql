-- 神访 B11：开放题口述转写（交叉数据：带租户与访问员）
-- 依据：docs/plans/2026-12-13-神访整体开发规划.md 第 8 节 B11

CREATE TABLE gs_dictation (
    dictation_id bigint                 NOT NULL,
    sheet_id     bigint                 NOT NULL,
    task_id      bigint                 NOT NULL,
    visitor_id   bigint                 NOT NULL,
    question_key character varying(64)  NOT NULL,
    object_key   character varying(500) NOT NULL,
    store        character varying(10)  NOT NULL,
    content_type character varying(100) NOT NULL,
    file_size    bigint                 NOT NULL,
    duration_sec integer                NOT NULL,
    status       character varying(20)  DEFAULT 'transcribing'::character varying NOT NULL,
    transcript   text,
    organized    text,
    error        character varying(500),
    attempts     integer                DEFAULT 0 NOT NULL,
    tenant_id   character varying(20)  DEFAULT '000000'::character varying,
    create_dept bigint,
    create_by   bigint,
    create_time timestamp without time zone,
    update_by   bigint,
    update_time timestamp without time zone,
    CONSTRAINT pk_gs_dictation PRIMARY KEY (dictation_id)
);
CREATE INDEX idx_gs_dictation_question ON gs_dictation (tenant_id, task_id, question_key);
CREATE INDEX idx_gs_dictation_visitor ON gs_dictation (visitor_id, status);
-- 重试扫描：按更新时间找出长时间仍在转写的记录
CREATE INDEX idx_gs_dictation_transcribing ON gs_dictation (update_time) WHERE status = 'transcribing';
COMMENT ON TABLE gs_dictation IS '神访口述记录（交叉数据：带租户与访问员）';
COMMENT ON COLUMN gs_dictation.dictation_id IS '口述编号';
COMMENT ON COLUMN gs_dictation.sheet_id IS '答卷编号';
COMMENT ON COLUMN gs_dictation.task_id IS '任务编号';
COMMENT ON COLUMN gs_dictation.visitor_id IS '访问员编号';
COMMENT ON COLUMN gs_dictation.question_key IS '题目标识';
COMMENT ON COLUMN gs_dictation.object_key IS '录音对象键';
COMMENT ON COLUMN gs_dictation.store IS '存储：s3、local';
COMMENT ON COLUMN gs_dictation.content_type IS '内容类型（按扩展名规范化）';
COMMENT ON COLUMN gs_dictation.file_size IS '文件大小（字节）';
COMMENT ON COLUMN gs_dictation.duration_sec IS '录音时长（秒，客户端上报）';
COMMENT ON COLUMN gs_dictation.status IS '状态：transcribing 转写中，done 完成，failed 失败';
COMMENT ON COLUMN gs_dictation.transcript IS '转写原文（访问员可修改）';
COMMENT ON COLUMN gs_dictation.organized IS '整理后的书面答案';
COMMENT ON COLUMN gs_dictation.error IS '失败原因';
COMMENT ON COLUMN gs_dictation.attempts IS '转写已尝试次数（达到 3 次记为 failed）';
COMMENT ON COLUMN gs_dictation.tenant_id IS '租户编号';
COMMENT ON COLUMN gs_dictation.create_dept IS '创建部门';
COMMENT ON COLUMN gs_dictation.create_by IS '创建者';
COMMENT ON COLUMN gs_dictation.create_time IS '创建时间';
COMMENT ON COLUMN gs_dictation.update_by IS '更新者';
COMMENT ON COLUMN gs_dictation.update_time IS '更新时间';
