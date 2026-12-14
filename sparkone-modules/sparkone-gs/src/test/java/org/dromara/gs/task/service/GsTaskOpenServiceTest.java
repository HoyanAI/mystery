package org.dromara.gs.task.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.invitation.mapper.GsAdmissionMapper;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.dromara.gs.visitor.GsVisitorConstants;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.dromara.gs.visitor.mapper.GsVisitorMapper;
import com.baomidou.mybatisplus.core.conditions.AbstractWrapper;
import org.dromara.gs.invitation.domain.GsAdmission;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 开放规则：访问员已认证 × 轮次要求准入 × 本轮准入已通过 的组合
 */
@Tag("dev")
@Tag("prod")
class GsTaskOpenServiceTest {

    @BeforeAll
    static void initTableInfo() {
        com.baomidou.mybatisplus.core.MybatisConfiguration cfg = new com.baomidou.mybatisplus.core.MybatisConfiguration();
        org.apache.ibatis.builder.MapperBuilderAssistant a = new org.apache.ibatis.builder.MapperBuilderAssistant(cfg, "");
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(a, GsTask.class);
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(a, org.dromara.gs.invitation.domain.GsAdmission.class);
    }

    @Test
    void canOpenTruthTable() {
        // verified, required, passed -> open
        assertTrue(GsTaskOpenService.canOpen(true, false, false));
        assertTrue(GsTaskOpenService.canOpen(true, false, true));
        assertFalse(GsTaskOpenService.canOpen(true, true, false));
        assertTrue(GsTaskOpenService.canOpen(true, true, true));
        // 未认证一律不开放
        assertFalse(GsTaskOpenService.canOpen(false, false, false));
        assertFalse(GsTaskOpenService.canOpen(false, false, true));
        assertFalse(GsTaskOpenService.canOpen(false, true, false));
        assertFalse(GsTaskOpenService.canOpen(false, true, true));
    }

    /** 条件里同时带着本轮(2)和本访问员(3)的值；参数是惰性生成的，先取一次 SQL 片段 */
    static boolean hasRoundAndVisitor(AbstractWrapper<?, ?, ?> aw) {
        aw.getSqlSegment();
        return aw.getParamNameValuePairs().values().containsAll(List.of(2L, 3L));
    }
    private final GsTaskMapper taskMapper = mock(GsTaskMapper.class);
    private final GsRoundMapper roundMapper = mock(GsRoundMapper.class);
    private final GsVisitorMapper visitorMapper = mock(GsVisitorMapper.class);
    private final GsAdmissionMapper admissionMapper = mock(GsAdmissionMapper.class);
    private final GsAuditLogService audit = mock(GsAuditLogService.class);

    private GsTaskOpenService service() {
        return new GsTaskOpenService(taskMapper, roundMapper, visitorMapper, admissionMapper, audit);
    }

    private static GsTask gated() {
        GsTask t = new GsTask();
        t.setTaskId(1L);
        t.setRoundId(2L);
        t.setVisitorId(3L);
        t.setStatus(GsTaskStatus.GATED);
        return t;
    }

    private void setup(String authStatus, String visitorStatus, boolean admissionRequired, boolean admissionPassed, int updateRows) {
        GsVisitor v = new GsVisitor();
        v.setVisitorId(3L);
        v.setAuthStatus(authStatus);
        v.setStatus(visitorStatus);
        when(visitorMapper.selectById(3L)).thenReturn(v);
        GsRound r = new GsRound();
        r.setRoundId(2L);
        r.setAdmissionRequired(admissionRequired);
        when(roundMapper.selectById(2L)).thenReturn(r);
        // 只有查询条件里同时带着本轮(2)和本访问员(3)才算准入通过，查错轮次或访问员会得到 false
        when(admissionMapper.exists(any(Wrapper.class))).thenReturn(false);
        when(admissionMapper.exists(argThat((Wrapper<GsAdmission> w) -> w instanceof AbstractWrapper<?, ?, ?> aw
            && hasRoundAndVisitor(aw)))).thenReturn(admissionPassed);
        when(taskMapper.update(any(), any(Wrapper.class))).thenReturn(updateRows);
    }

    @Test
    void verifiedAndNoAdmissionRequiredOpens() {
        setup(GsVisitorConstants.AUTH_VERIFIED, GsVisitorConstants.STATUS_NORMAL, false, false, 1);
        assertTrue(service().tryOpen(gated()));
        verify(audit).record(eq(GsAuditLogService.BIZ_TASK), eq(1L), eq("open"), any(), any(), any());
    }

    @Test
    void verifiedButAdmissionRequiredAndNotPassedStaysGated() {
        setup(GsVisitorConstants.AUTH_VERIFIED, GsVisitorConstants.STATUS_NORMAL, true, false, 1);
        assertFalse(service().tryOpen(gated()));
        verify(taskMapper, never()).update(any(), any(Wrapper.class));
    }

    @Test
    void admissionOfAnotherVisitorOrRoundDoesNotCount() {
        setup(GsVisitorConstants.AUTH_VERIFIED, GsVisitorConstants.STATUS_NORMAL, true, true, 1);
        GsTask otherVisitor = gated();
        otherVisitor.setVisitorId(4L);
        GsVisitor v4 = new GsVisitor();
        v4.setAuthStatus(GsVisitorConstants.AUTH_VERIFIED);
        v4.setStatus(GsVisitorConstants.STATUS_NORMAL);
        when(visitorMapper.selectById(4L)).thenReturn(v4);
        assertFalse(service().tryOpen(otherVisitor));
        GsTask otherRound = gated();
        otherRound.setRoundId(9L);
        GsRound r9 = new GsRound();
        r9.setAdmissionRequired(true);
        when(roundMapper.selectById(9L)).thenReturn(r9);
        assertFalse(service().tryOpen(otherRound));
    }

    @Test
    void verifiedAndAdmissionPassedOpens() {
        setup(GsVisitorConstants.AUTH_VERIFIED, GsVisitorConstants.STATUS_NORMAL, true, true, 1);
        assertTrue(service().tryOpen(gated()));
    }

    @Test
    void unverifiedStaysGatedEvenWhenAdmissionPassed() {
        setup(GsVisitorConstants.AUTH_PENDING, GsVisitorConstants.STATUS_NORMAL, true, true, 1);
        assertFalse(service().tryOpen(gated()));
        setup(GsVisitorConstants.AUTH_REGISTERED, GsVisitorConstants.STATUS_NORMAL, false, false, 1);
        assertFalse(service().tryOpen(gated()));
        verify(taskMapper, never()).update(any(), any(Wrapper.class));
    }

    @Test
    void disabledVisitorDoesNotOpen() {
        setup(GsVisitorConstants.AUTH_VERIFIED, GsVisitorConstants.STATUS_DISABLED, false, false, 1);
        assertFalse(service().tryOpen(gated()));
    }

    @Test
    void onlyGatedTasksWithOwnerAreConsidered() {
        GsTask t = gated();
        t.setStatus(GsTaskStatus.UNASSIGNED);
        assertFalse(service().tryOpen(t));
        GsTask noOwner = gated();
        noOwner.setVisitorId(null);
        assertFalse(service().tryOpen(noOwner));
        assertFalse(service().tryOpen(null));
        verify(visitorMapper, never()).selectById(any(java.io.Serializable.class));
    }

    @Test
    void conditionalUpdateLostRaceReturnsFalseWithoutAudit() {
        setup(GsVisitorConstants.AUTH_VERIFIED, GsVisitorConstants.STATUS_NORMAL, false, false, 0);
        assertFalse(service().tryOpen(gated()));
        verify(audit, never()).record(anyString(), any(), anyString(), any(), any(), any());
    }
}
