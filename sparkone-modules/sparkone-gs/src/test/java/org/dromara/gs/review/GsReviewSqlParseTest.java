package org.dromara.gs.review;

import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

/**
 * 租户拦截器用 JSqlParser 解析所有 SQL：确认 B10 新增的列名（comment 等）与过滤子查询能被解析，
 * 避免到运行时才发现拦截器报错
 */
@Tag("dev")
@Tag("prod")
class GsReviewSqlParseTest {

    @Test
    void newColumnsParse() {
        assertDoesNotThrow(() -> CCJSqlParserUtil.parse(
            "INSERT INTO gs_answer_item (item_id, sheet_id, layer, value, comment, judge_status, judge_attempts, operator)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?, ?)"));
        assertDoesNotThrow(() -> CCJSqlParserUtil.parse(
            "UPDATE gs_answer_item SET comment = ?, judge_status = ?, judge_attempts = ?, update_time = ?"
                + " WHERE item_id = ? AND judge_status = ?"));
        assertDoesNotThrow(() -> CCJSqlParserUtil.parse(
            "SELECT item_id, comment, judge_status FROM gs_answer_item WHERE layer = ? AND update_time <= ?"));
        assertDoesNotThrow(() -> CCJSqlParserUtil.parse(
            "SELECT task_id FROM gs_task WHERE status IN (?, ?) AND EXISTS (select 1 from gs_answer_item i"
                + " join gs_answer_sheet s on s.sheet_id = i.sheet_id where i.task_id = gs_task.task_id"
                + " and s.visitor_id = gs_task.visitor_id and i.layer = 'ai' and i.judge_status = 'failed')"));
        assertDoesNotThrow(() -> CCJSqlParserUtil.parse(
            "UPDATE gs_visitor SET completed_count = completed_count + 1, last_executed_date = GREATEST(COALESCE(last_executed_date,"
                + " DATE '2026-12-14'), DATE '2026-12-14') WHERE visitor_id = ?"));
    }
}
