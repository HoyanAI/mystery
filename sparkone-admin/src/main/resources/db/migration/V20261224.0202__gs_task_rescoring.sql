-- 只迁移旧版仍在等待 CK 复核的补正重交。暂存判定不改变流转，QC 直退、换人、后续已流转均不计入。
WITH flow AS (
    SELECT t.task_id, t.visitor_id, t.current_step, a.action, a.before_value, a.after_value,
           row_number() OVER (PARTITION BY t.task_id ORDER BY a.oper_time DESC, a.log_id DESC) AS seq
    FROM gs_task t
    JOIN gs_audit_log a ON a.tenant_id = t.tenant_id AND a.biz_type = 'task' AND a.biz_id = t.task_id
    WHERE t.status = 'scoring'
      AND a.action IN ('submit', 'enter_review', 'pass', 'return_step', 'return_visitor', 'release', 'release_batch')
)
UPDATE gs_task t SET status = 'rescoring'
FROM flow e
JOIN flow s ON s.task_id = e.task_id AND s.seq = 2
JOIN flow r ON r.task_id = e.task_id AND r.seq = 3
WHERE t.task_id = e.task_id AND t.status = 'scoring'
  AND e.seq = 1 AND e.action = 'enter_review' AND e.after_value->>'step' = t.current_step
  AND s.action = 'submit' AND s.before_value->>'status' = 'returned'
  AND s.before_value->>'visitorId' = t.visitor_id::text
  AND r.action = 'return_visitor' AND r.before_value->>'status' = 'scoring';

COMMENT ON COLUMN gs_task.status IS '状态：unassigned 待分配，gated 待准入，ready 待执行，doing 执行中，scoring 评分中，rescoring 待重评，qc 待 QC，returned 待补正，released 已放行，cancelled 已取消';
