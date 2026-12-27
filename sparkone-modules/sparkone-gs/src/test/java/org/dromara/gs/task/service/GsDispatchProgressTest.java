package org.dromara.gs.task.service;

import org.dromara.gs.exam.engine.ExamStates;
import org.dromara.gs.invitation.GsInvitationStatus;
import org.dromara.gs.invitation.domain.GsInvitation;
import org.dromara.gs.round.GsRoundStatus;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.domain.vo.GsTaskVo;
import org.dromara.gs.visitor.GsVisitorConstants;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@Tag("dev")
class GsDispatchProgressTest {
    @Test
    void onlyEligibleInvitationsAffectStageAndAssignedTasksKeepTheirStatus() {
        GsTask task = new GsTask();
        task.setTaskId(1L);
        task.setStatus(GsTaskStatus.UNASSIGNED);
        List<GsInvitation> open = List.of(invite(10L, GsInvitationStatus.SENT),
            invite(11L, GsInvitationStatus.ACCEPTED), invite(12L, GsInvitationStatus.ACCEPTED));
        var mixed = GsDispatchProgress.summarize(open, Set.of(12L));
        assertEquals(new GsDispatchProgress.Replies(1, 1), mixed.get(1L));
        assertEquals("awaiting_selection", new GsDispatchProgress.Progress(null, mixed).stage(task));
        var pending = GsDispatchProgress.summarize(open, Set.of(11L, 12L));
        assertEquals("awaiting_reply", new GsDispatchProgress.Progress(null, pending).stage(task));
        var empty = GsDispatchProgress.summarize(open, Set.of(10L, 11L, 12L));
        assertEquals("unassigned", new GsDispatchProgress.Progress(null, empty).stage(task));
        task.setStatus(GsTaskStatus.GATED);
        assertEquals("gated", new GsDispatchProgress.Progress(null, mixed).stage(task));
    }

    private GsInvitation invite(long visitor, String status) {
        GsInvitation invitation = new GsInvitation();
        invitation.setVisitorId(visitor);
        invitation.setTaskId(1L);
        invitation.setStatus(status);
        return invitation;
    }

    @Test
    void certificationAndTrainingAreIndependent() {
        GsVisitor visitor = new GsVisitor();
        visitor.setStatus(GsVisitorConstants.STATUS_NORMAL);
        visitor.setAuthStatus(GsVisitorConstants.AUTH_PENDING);
        GsRound round = new GsRound();
        round.setStatus(GsRoundStatus.RUNNING);
        round.setAdmissionRequired(true);
        GsTaskVo row = new GsTaskVo();
        GsDispatchProgress.describeGate(row, round, visitor, false);
        assertTrue(row.getCanAdmit());
        assertEquals("待培训准入、待实名认证", row.getGateReason());
        GsDispatchProgress.describeGate(row, round, visitor, true);
        assertFalse(row.getCanAdmit());
        assertEquals("待实名认证", row.getGateReason());
        round.setAdmissionRequired(false);
        GsDispatchProgress.describeGate(row, round, visitor, false);
        assertFalse(row.getCanAdmit());
        assertEquals("待实名认证", row.getGateReason());
        round.setAdmissionRequired(true);
        visitor.setAuthStatus(GsVisitorConstants.AUTH_VERIFIED);
        GsDispatchProgress.describeGate(row, round, visitor, false);
        assertTrue(row.getCanAdmit());
        assertEquals("待培训准入", row.getGateReason());
        round.setStatus(GsRoundStatus.FINISHED);
        GsDispatchProgress.describeGate(row, round, visitor, false);
        assertFalse(row.getCanAdmit());
    }

    @Test
    void gateReasonShowsExamProgress() {
        GsTaskVo row = new GsTaskVo();
        row.setGateReason("待培训准入、待实名认证");
        GsDispatchProgress.describeExam(row, null);
        assertEquals("待培训准入、待实名认证", row.getGateReason());
        GsDispatchProgress.describeExam(row, new ExamStates.Progress(ExamStates.FAILED, 1, 2));
        assertEquals("待考试（已考 2 次未通过）、待实名认证", row.getGateReason());
    }
}
