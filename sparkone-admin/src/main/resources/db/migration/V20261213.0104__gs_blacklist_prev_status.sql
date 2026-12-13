-- 黑名单记录拉黑前访问员的账号状态，解除时恢复（例如拉黑前已被停用的，解除后仍是停用）
ALTER TABLE gs_visitor_blacklist ADD COLUMN visitor_prev_status character(1);

COMMENT ON COLUMN gs_visitor_blacklist.visitor_prev_status IS '拉黑前访问员的账号状态：0 正常，1 停用；解除时恢复，为空按 0';
