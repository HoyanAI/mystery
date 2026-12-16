CREATE TABLE gs_answer_submission (
    submission_id bigint PRIMARY KEY,
    tenant_id varchar(20) NOT NULL,
    sheet_id bigint NOT NULL,
    task_id bigint NOT NULL,
    visitor_id bigint NOT NULL,
    version_id bigint NOT NULL,
    submit_no integer NOT NULL,
    submitted_at timestamp without time zone NOT NULL,
    answers jsonb NOT NULL,
    attachments jsonb NOT NULL,
    create_dept bigint,
    create_by bigint,
    create_time timestamp without time zone,
    update_by bigint,
    update_time timestamp without time zone,
    CONSTRAINT uk_gs_answer_submission_no UNIQUE (tenant_id, sheet_id, submit_no)
);
CREATE INDEX idx_gs_answer_submission_task ON gs_answer_submission (tenant_id, task_id);

COMMENT ON TABLE gs_answer_submission IS '正式提交时保存的访问员原答案和附件引用';
COMMENT ON COLUMN gs_answer_submission.submission_id IS '提交快照编号';
COMMENT ON COLUMN gs_answer_submission.tenant_id IS '品牌租户编号';
COMMENT ON COLUMN gs_answer_submission.sheet_id IS '原访问员答卷编号';
COMMENT ON COLUMN gs_answer_submission.task_id IS '原任务编号';
COMMENT ON COLUMN gs_answer_submission.visitor_id IS '原访问员编号';
COMMENT ON COLUMN gs_answer_submission.version_id IS '问卷版本编号';
COMMENT ON COLUMN gs_answer_submission.submit_no IS '同一答卷的正式提交序号';
COMMENT ON COLUMN gs_answer_submission.submitted_at IS '本次提交时间';
COMMENT ON COLUMN gs_answer_submission.answers IS '题目标识到访问员原答案的映射';
COMMENT ON COLUMN gs_answer_submission.attachments IS '附件编号及所属题目标识的列表';
COMMENT ON COLUMN gs_answer_submission.create_dept IS '创建部门';
COMMENT ON COLUMN gs_answer_submission.create_by IS '创建者';
COMMENT ON COLUMN gs_answer_submission.create_time IS '创建时间';
COMMENT ON COLUMN gs_answer_submission.update_by IS '更新者';
COMMENT ON COLUMN gs_answer_submission.update_time IS '更新时间';
COMMENT ON COLUMN gs_attachment.status IS '附件状态。archived 仅历史可读，archived_cleared 是已到期清除的历史附件';
