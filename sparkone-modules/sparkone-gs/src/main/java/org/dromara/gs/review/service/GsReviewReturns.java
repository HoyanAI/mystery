package org.dromara.gs.review.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.satoken.utils.LoginHelper;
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
    // 与列表和详情相同，按时间、编号判定最近一次流转。分页前过滤，保证总数和跨页待办一致。
    static final String PENDING = """
        select 1 from gs_audit_log a
        where a.biz_type = 'task' and a.biz_id = gs_task.task_id and a.action = 'return_step'
          and jsonb_extract_path_text(a.after_value, 'step') = gs_task.current_step
          and {0} = (
            select p.operator from gs_audit_log p
            where p.biz_type = 'task' and p.biz_id = a.biz_id and p.action = 'pass'
              and cast(gs_task.visitor_id as text) = (
                select jsonb_extract_path_text(s.before_value, 'visitorId') from gs_audit_log s
                where s.biz_type = 'task' and s.biz_id = p.biz_id and s.action = 'submit'
                  and (s.oper_time < p.oper_time or (s.oper_time = p.oper_time and s.log_id < p.log_id))
                order by s.oper_time desc, s.log_id desc limit 1
              )
            order by p.oper_time, p.log_id limit 1
          )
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

    // task/submit 的 beforeValue 记录访问员。一次提交到下次提交之间的流转都属于该访问员的答卷。
    // 同人补正重交沿用首次通过人，改派后另一人的答卷独立计算。结果仍然最新在前。
    static List<GsAuditLog> sheetFlow(Long visitorId, List<GsAuditLog> taskFlow) {
        List<GsAuditLog> result = new ArrayList<>();
        boolean current = false;
        for (int i = taskFlow.size() - 1; i >= 0; i--) {
            GsAuditLog event = taskFlow.get(i);
            if ("submit".equals(event.getAction())) {
                var before = QuestionnaireJson.read(event.getBeforeValue());
                current = visitorId != null && before != null && visitorId.toString().equals(before.path("visitorId").asString(""));
            } else if (current) {
                result.add(event);
            }
        }
        Collections.reverse(result);
        return result;
    }

    /** 按时间从早到晚找第一次通过，后续通过、改判及 QC 操作均不得更换负责人。 */
    static boolean readOnly(List<GsAuditLog> flow, Long userId) {
        for (int i = flow.size() - 1; i >= 0; i--) {
            GsAuditLog event = flow.get(i);
            if ("pass".equals(event.getAction())) {
                return userId == null || !userId.equals(event.getOperator());
            }
        }
        // 只有能确认是待初审的答卷才允许首次处理。已退回却缺少通过记录时保持只读。
        return flow.isEmpty() || flow.stream().anyMatch(event -> "return_step".equals(event.getAction()));
    }

    void requireOwner(GsTask task) {
        var events = flow(List.of(task.getTaskId())).getOrDefault(task.getTaskId(), List.of());
        var sheet = sheetFlow(task.getVisitorId(), events);
        if (readOnly(sheet, LoginHelper.getUserId())) {
            throw new ServiceException("该答卷仅限首次审核通过的 CK 处理");
        }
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
