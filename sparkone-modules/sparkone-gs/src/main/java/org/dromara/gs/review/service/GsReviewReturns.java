package org.dromara.gs.review.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.dromara.gs.audit.domain.GsAuditLog;
import org.dromara.gs.audit.mapper.GsAuditLogMapper;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.config.domain.vo.GsAuditStep;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.review.GsAuditFlow;
import org.dromara.gs.review.domain.vo.GsReviewReturnVo;
import org.dromara.gs.review.domain.vo.GsReviewTaskVo;
import org.dromara.gs.task.GsTaskStatus;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 从任务审计还原内部退回。只认流转动作，保存判定等操作不会消除待办。 */
@Component
@RequiredArgsConstructor
class GsReviewReturns {

    private final GsAuditLogMapper logs;
    private static final List<String> FLOW = List.of("enter_review", "pass", "return_step", "return_visitor", "release", "release_batch");
    // 与列表和详情相同，按时间、编号判定最近一次流转。分页前过滤，保证总数和跨页待办一致。
    static final String PENDING = """
        select 1 from gs_audit_log a
        where a.biz_type = 'task' and a.biz_id = gs_task.task_id and a.action = 'return_step'
          and jsonb_extract_path_text(a.after_value, 'step') = gs_task.current_step
          and not exists (
            select 1 from gs_audit_log n
            where n.biz_type = 'task' and n.biz_id = a.biz_id and n.action in ('%s')
              and (n.oper_time > a.oper_time or (n.oper_time = a.oper_time and n.log_id > a.log_id))
          )
        """.formatted(String.join("','", FLOW));

    Map<Long, List<GsAuditLog>> flow(Collection<Long> ids) {
        return logs.selectList(new LambdaQueryWrapper<GsAuditLog>()
                .eq(GsAuditLog::getBizType, GsAuditLogService.BIZ_TASK)
                .in(GsAuditLog::getBizId, ids)
                .in(GsAuditLog::getAction, FLOW)
                .orderByDesc(GsAuditLog::getOperTime, GsAuditLog::getLogId))
            .stream().collect(Collectors.groupingBy(GsAuditLog::getBizId));
    }

    static GsReviewReturnVo pending(GsReviewTaskVo row, List<GsAuditStep> steps, List<GsAuditLog> flow) {
        return isPending(row, flow) ? describe(steps, flow.getFirst(), null) : null;
    }

    static boolean isPending(GsReviewTaskVo row, List<GsAuditLog> flow) {
        if (flow.isEmpty() || !GsTaskStatus.SCORING.equals(row.getStatus())) {
            return false;
        }
        GsAuditLog latest = flow.getFirst();
        return "return_step".equals(latest.getAction()) && step(latest.getAfterValue()).equals(row.getCurrentStep());
    }

    static List<GsReviewReturnVo> history(List<GsAuditStep> steps, List<GsAuditLog> flow, Function<Long, String> operatorName) {
        return flow.stream().filter(log -> "return_step".equals(log.getAction()))
            .map(log -> describe(steps, log, log.getOperator() == null ? null : operatorName.apply(log.getOperator())))
            .toList();
    }

    private static GsReviewReturnVo describe(List<GsAuditStep> steps, GsAuditLog log, String operator) {
        return new GsReviewReturnVo(GsAuditFlow.targetName(steps, step(log.getBeforeValue())),
            GsAuditFlow.targetName(steps, step(log.getAfterValue())), log.getReason(), log.getOperTime(), operator);
    }

    private static String step(String value) {
        return QuestionnaireJson.read(value).path("step").asString("");
    }
}
