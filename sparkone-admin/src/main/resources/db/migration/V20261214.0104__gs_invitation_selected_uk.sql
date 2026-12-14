-- 神访 B8 补强：同一任务同一时刻只能有一条已选中的邀请（承接人唯一），作为应用层加锁之外的兜底
CREATE UNIQUE INDEX uk_gs_invitation_selected ON gs_invitation (tenant_id, task_id) WHERE status = 'selected';
