-- 旧草稿没有逐题确认记录，保留已有作答，从首题开始确认。空数组表示只剩正式交卷。
ALTER TABLE gs_answer_sheet ADD COLUMN pending_questions jsonb,
                            ADD COLUMN completed_count integer NOT NULL DEFAULT 0;
COMMENT ON COLUMN gs_answer_sheet.pending_questions IS '按问卷顺序排列的待确认候选题，首项为当前题，null 表示未开始逐题确认';
COMMENT ON COLUMN gs_answer_sheet.completed_count IS '本次填写或补正中已确认的题数';
