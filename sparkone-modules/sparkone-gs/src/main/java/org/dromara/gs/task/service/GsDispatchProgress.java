package org.dromara.gs.task.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.dispatch.service.GsRepeatRule;
import org.dromara.gs.exam.engine.ExamStates;
import org.dromara.gs.exam.service.GsRoundExamService;
import org.dromara.gs.invitation.GsInvitationStatus;
import org.dromara.gs.invitation.domain.GsAdmission;
import org.dromara.gs.invitation.domain.GsInvitation;
import org.dromara.gs.invitation.mapper.GsAdmissionMapper;
import org.dromara.gs.invitation.mapper.GsInvitationMapper;
import org.dromara.gs.round.GsRoundStatus;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.domain.vo.GsTaskVo;
import org.dromara.gs.visitor.GsVisitorConstants;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** 项目详情的派店进度。只细分展示，不改变任务和历史邀请的实际状态。 */
@Service
@RequiredArgsConstructor
public class GsDispatchProgress {
    private final GsRoundMapper roundMapper;
    private final GsInvitationMapper invitationMapper;
    private final GsAdmissionMapper admissionMapper;
    private final GsRoundExamService roundExamService;
    private final GsRepeatRule repeatRule;

    /** 一店可同时有人接受和等待回复，选人优先。 */
    record Replies(int pending, int accepted) {
        static final Replies EMPTY = new Replies(0, 0);

        String stage() {
            return accepted > 0 ? "awaiting_selection" : pending > 0 ? "awaiting_reply" : GsTaskStatus.UNASSIGNED;
        }
    }

    /** 在分页前按同一份邀请汇总筛选，避免翻页后漏店或重复计数。 */
    public record Progress(GsRound round, Map<Long, Replies> replies) {
        public String stage(GsTask task) {
            return GsTaskStatus.UNASSIGNED.equals(task.getStatus())
                ? replies.getOrDefault(task.getTaskId(), Replies.EMPTY).stage() : task.getStatus();
        }

        public void filter(LambdaQueryWrapper<GsTask> query, List<String> stages) {
            if (stages == null || stages.isEmpty()) {
                return;
            }
            // 已有有效邀请的任务从“待分配”中移出，再按选中的阶段纳入。
            List<Long> included = replies.entrySet().stream()
                .filter(e -> stages.contains(e.getValue().stage())).map(Map.Entry::getKey).toList();
            query.and(w -> {
                w.nested(raw -> {
                    raw.in(GsTask::getStatus, stages);
                    if (stages.contains(GsTaskStatus.UNASSIGNED) && !replies.isEmpty()) {
                        raw.and(t -> t.ne(GsTask::getStatus, GsTaskStatus.UNASSIGNED)
                            .or().notIn(GsTask::getTaskId, replies.keySet()));
                    }
                });
                if (!included.isEmpty()) {
                    w.or(t -> t.eq(GsTask::getStatus, GsTaskStatus.UNASSIGNED).in(GsTask::getTaskId, included));
                }
            });
        }
    }

    /** 仅有派店查看权限时可查邀请和准入，严格限定在所选品牌、项目、轮次。 */
    public Progress load(Long projectId, Long roundId) {
        StpUtil.checkPermission("gs:dispatch:list");
        GsRound round = roundId == null ? null : roundMapper.selectById(roundId);
        if (round == null || !round.getProjectId().equals(projectId)) {
            throw new ServiceException("请选择本项目的轮次");
        }
        Date now = new Date();
        List<GsInvitation> open = invitationMapper.selectList(new LambdaQueryWrapper<GsInvitation>()
            .select(GsInvitation::getTaskId, GsInvitation::getVisitorId, GsInvitation::getStatus)
            .eq(GsInvitation::getRoundId, roundId)
            .and(w -> w.eq(GsInvitation::getStatus, GsInvitationStatus.ACCEPTED)
                .or(t -> t.eq(GsInvitation::getStatus, GsInvitationStatus.SENT).gt(GsInvitation::getExpireTime, now))));
        Set<Long> candidates = open.stream().map(GsInvitation::getVisitorId).collect(Collectors.toSet());
        Set<Long> blocked = repeatRule.blockedReasons(round, candidates, now).keySet();
        return new Progress(round, summarize(open, blocked));
    }

    /** 已承接其他门店的候选人只留在历史记录中。 */
    static Map<Long, Replies> summarize(List<GsInvitation> open, Set<Long> blocked) {
        Map<Long, Replies> result = new HashMap<>();
        for (GsInvitation invitation : open) {
            if (blocked.contains(invitation.getVisitorId())) {
                continue;
            }
            Long id = invitation.getTaskId();
            Replies previous = result.getOrDefault(id, Replies.EMPTY);
            result.put(id, GsInvitationStatus.ACCEPTED.equals(invitation.getStatus())
                ? new Replies(previous.pending(), previous.accepted() + 1)
                : new Replies(previous.pending() + 1, previous.accepted()));
        }
        return result;
    }

    /** 只对当前页待准入的承接人批量查询本轮准入记录。 */
    public void decorate(Progress progress, List<GsTaskVo> rows, Map<Long, GsVisitor> visitors) {
        GsRound round = progress.round();
        Set<Long> gated = rows.stream().filter(row -> GsTaskStatus.GATED.equals(row.getStatus()))
            .map(GsTaskVo::getVisitorId).collect(Collectors.toSet());
        Set<Long> passed = gated.isEmpty() || !Boolean.TRUE.equals(round.getAdmissionRequired()) ? Set.of()
            : admissionMapper.selectList(new LambdaQueryWrapper<GsAdmission>()
                .select(GsAdmission::getVisitorId).eq(GsAdmission::getRoundId, round.getRoundId())
                .in(GsAdmission::getVisitorId, gated).eq(GsAdmission::getPassed, true))
                .stream().map(GsAdmission::getVisitorId).collect(Collectors.toSet());
        Map<Long, ExamStates.Progress> exams = roundExamService.progress(round,
            gated.stream().filter(id -> !passed.contains(id)).toList());
        for (GsTaskVo row : rows) {
            row.setDispatchStage(row.getStatus());
            if (GsTaskStatus.UNASSIGNED.equals(row.getStatus())) {
                Replies replies = progress.replies().getOrDefault(row.getTaskId(), Replies.EMPTY);
                row.setDispatchStage(replies.stage());
                row.setPendingInviteCount(replies.pending());
                row.setAcceptedInviteCount(replies.accepted());
            } else if (GsTaskStatus.GATED.equals(row.getStatus())) {
                describeGate(row, round, visitors.get(row.getVisitorId()), passed.contains(row.getVisitorId()));
                describeExam(row, exams.get(row.getVisitorId()));
            }
        }
    }

    /** 本轮配置了考试时，把笼统的“待培训准入”换成具体的考试情况。 */
    static void describeExam(GsTaskVo row, ExamStates.Progress exam) {
        if (exam == null || row.getGateReason() == null) {
            return;
        }
        String detail = switch (exam.state()) {
            case ExamStates.DOING -> "待考试（考试中）";
            case ExamStates.FAILED -> "待考试（已考 " + exam.total() + " 次未通过）";
            case ExamStates.EXHAUSTED -> "待考试（次数已用完）";
            default -> "待考试（未考）";
        };
        row.setGateReason(row.getGateReason().replace("待培训准入", detail));
    }

    /** 手工准入只处理培训条件，不能替代实名认证。 */
    static void describeGate(GsTaskVo row, GsRound round, GsVisitor visitor, boolean passed) {
        boolean normal = visitor != null && GsVisitorConstants.STATUS_NORMAL.equals(visitor.getStatus());
        boolean training = Boolean.TRUE.equals(round.getAdmissionRequired()) && !passed;
        row.setCanAdmit(normal && training && !GsRoundStatus.FINISHED.equals(round.getStatus()));
        if (!normal) {
            row.setGateReason("访问员账号不可用");
        } else if (!GsVisitorConstants.AUTH_VERIFIED.equals(visitor.getAuthStatus())) {
            row.setGateReason(training ? "待培训准入、待实名认证" : "待实名认证");
        } else if (training) {
            row.setGateReason("待培训准入");
        }
    }
}
