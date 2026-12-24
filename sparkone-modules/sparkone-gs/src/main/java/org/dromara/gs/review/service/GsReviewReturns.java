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
import org.dromara.gs.task.domain.GsTask;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 从任务审计还原内部退回。只认流转动作，保存判定等操作不会消除待办。 */
@Component
@RequiredArgsConstructor
public class GsReviewReturns {

    private final GsAuditLogMapper logs;
    private static final List<String> FLOW = List.of("submit", "enter_review", "pass", "return_step", "return_visitor", "release", "release_batch");
    private static final String RECENT_FLOW = """
        select n.log_id from gs_audit_log n
        where n.biz_type = 'task' and n.biz_id = gs_task.task_id and n.action in ('%s')
        order by n.oper_time desc, n.log_id desc
        """.formatted(String.join("','", FLOW));
    static final String INTERNAL_RETURN = """
        select 1 from gs_audit_log a
        where a.biz_type = 'task' and a.biz_id = gs_task.task_id
          and a.log_id = (%s limit 1)
          and jsonb_extract_path_text(a.after_value, 'step') = gs_task.current_step
          and a.action = 'return_step'
        """.formatted(RECENT_FLOW);

    /** 待重评直接用任务状态，评分中只有最近一次流转是内部退回才算共享待办。 */
    static void pendingFilter(LambdaQueryWrapper<GsTask> query) {
        query.eq(GsTask::getStatus, GsTaskStatus.RESCORING)
            .or(q -> q.eq(GsTask::getStatus, GsTaskStatus.SCORING).exists(INTERNAL_RETURN));
    }

    Map<Long, List<GsAuditLog>> flow(Collection<Long> ids) {
        return logs.selectList(new LambdaQueryWrapper<GsAuditLog>()
                .eq(GsAuditLog::getBizType, GsAuditLogService.BIZ_TASK)
                .in(GsAuditLog::getBizId, ids)
                .in(GsAuditLog::getAction, FLOW)
                .orderByDesc(GsAuditLog::getOperTime, GsAuditLog::getLogId))
            .stream().collect(Collectors.groupingBy(GsAuditLog::getBizId));
    }

    // task/submit 的 beforeValue 记录访问员。一次提交到下次提交之间的流转都属于该访问员的答卷。
    // 同人补正重交保留历史，改派后另一人的答卷独立计算。结果仍然最新在前。
    static List<GsAuditLog> sheetFlow(Long visitorId, List<GsAuditLog> taskFlow) {
        List<GsAuditLog> result = new ArrayList<>();
        boolean current = false;
        for (int i = taskFlow.size() - 1; i >= 0; i--) {
            GsAuditLog event = taskFlow.get(i);
            if ("submit".equals(event.getAction())) {
                current = visitorId != null && visitorId.toString().equals(value(event.getBeforeValue(), "visitorId"));
            } else if (current) {
                result.add(event);
            }
        }
        Collections.reverse(result);
        return result;
    }

    /** 调用方已检查当前账号能否处理答卷。补正按最近的实际流转识别。 */
    static GsReviewReturnVo pending(GsReviewTaskVo row, List<GsAuditStep> steps, List<GsAuditLog> flow) {
        if (flow.isEmpty() || !GsTaskStatus.isCkReview(row.getStatus())) {
            return null;
        }
        GsAuditLog latest = flow.getFirst();
        if (!value(latest.getAfterValue(), "step").equals(row.getCurrentStep())) {
            return null;
        }
        if (GsTaskStatus.SCORING.equals(row.getStatus()) && "return_step".equals(latest.getAction())) {
            return describe(steps, latest, null);
        }
        if (!GsTaskStatus.RESCORING.equals(row.getStatus()) || !"enter_review".equals(latest.getAction())
            || flow.size() < 3 || row.getVisitorId() == null) {
            return null;
        }
        GsAuditLog submit = flow.get(1);
        GsAuditLog returned = flow.get(2);
        if (!"submit".equals(submit.getAction()) || !GsTaskStatus.RETURNED.equals(value(submit.getBeforeValue(), "status"))
            || !row.getVisitorId().toString().equals(value(submit.getBeforeValue(), "visitorId"))
            || !"return_visitor".equals(returned.getAction()) || !GsTaskStatus.isCkReview(value(returned.getBeforeValue(), "status"))) {
            return null;
        }
        return new GsReviewReturnVo(GsAuditFlow.targetName(steps, value(returned.getBeforeValue(), "step")),
            GsAuditFlow.targetName(steps, row.getCurrentStep()), returned.getReason(), returned.getOperTime(), null, true);
    }

    static List<GsReviewReturnVo> history(List<GsAuditStep> steps, List<GsAuditLog> flow, Function<Long, String> operatorName) {
        return flow.stream().filter(log -> "return_step".equals(log.getAction()))
            .map(log -> describe(steps, log, log.getOperator() == null ? null : operatorName.apply(log.getOperator())))
            .toList();
    }

    private static GsReviewReturnVo describe(List<GsAuditStep> steps, GsAuditLog log, String operator) {
        return new GsReviewReturnVo(GsAuditFlow.targetName(steps, value(log.getBeforeValue(), "step")),
            GsAuditFlow.targetName(steps, value(log.getAfterValue(), "step")), log.getReason(), log.getOperTime(), operator, false);
    }

    private static String value(String json, String key) {
        var node = QuestionnaireJson.read(json);
        return node == null ? "" : node.path(key).asString("");
    }
}
