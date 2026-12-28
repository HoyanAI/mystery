package org.dromara.gs.exam.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.exam.GsExamSpace;
import org.dromara.gs.exam.domain.GsExamAttempt;
import org.dromara.gs.exam.domain.GsExamPaperVersion;
import org.dromara.gs.exam.domain.bo.GsExamAttemptQueryBo;
import org.dromara.gs.exam.domain.bo.GsExamResetBo;
import org.dromara.gs.exam.domain.vo.GsExamAttemptVo;
import org.dromara.gs.exam.mapper.GsExamAttemptMapper;
import org.dromara.gs.exam.mapper.GsExamPaperVersionMapper;
import org.dromara.gs.invitation.domain.GsAdmission;
import org.dromara.gs.invitation.mapper.GsAdmissionMapper;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.dromara.gs.visitor.mapper.GsVisitorMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@Tag("dev")
@Tag("prod")
class GsExamRecordServiceTest {

    private final GsExamPaperService papers = mock(GsExamPaperService.class);
    private final GsExamAttemptMapper attempts = mock(GsExamAttemptMapper.class);
    private final GsAdmissionMapper admissions = mock(GsAdmissionMapper.class);
    private final GsExamRecordService service = new GsExamRecordService(papers, attempts,
        mock(GsExamPaperVersionMapper.class), mock(GsVisitorMapper.class), mock(GsRoundMapper.class),
        admissions, mock(GsAuditLogService.class));

    @BeforeAll
    static void initTableInfo() {
        for (Class<?> type : List.of(GsExamAttempt.class, GsExamPaperVersion.class, GsAdmission.class, GsRound.class, GsVisitor.class)) {
            TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), type);
        }
    }

    private static GsExamAttempt submitted(long visitor, Long round, int no, boolean passed, boolean voided) {
        GsExamAttempt a = new GsExamAttempt();
        a.setVisitorId(visitor);
        a.setRoundId(round);
        a.setVersionId(7L);
        a.setAttemptNo(no);
        a.setStatus(GsExamAttempt.SUBMITTED);
        a.setPassed(passed);
        a.setVoided(voided);
        return a;
    }

    @Test
    void firstPassCountsTheEarliestSubmissionInThisVersionPerRound() {
        // 访问员 1 在 v1 已经考过两次，v2 首次即通过。
        // 访问员 2 在 v2 首次失败且被重置，第二次通过。
        // 访问员 3 跨轮均首考通过，仍只计一人。
        var s = GsExamRecordService.summarize(2, List.of(), List.of(
            submitted(1, 10L, 3, true, false),
            submitted(2, 10L, 4, true, false),
            submitted(2, 10L, 3, false, true),
            submitted(3, 10L, 2, true, false),
            submitted(3, 11L, 3, true, false)));
        assertEquals(3, s.visitorCount());
        assertEquals(3, s.passedCount());
        assertEquals(2, s.firstPassCount());
        assertEquals(5, s.submitCount());

        // 通识考试没有轮次，同样以该版本第一次提交为准。
        var global = GsExamRecordService.summarize(2, List.of(), List.of(
            submitted(1, null, 3, true, false),
            submitted(2, null, 2, false, true), submitted(2, null, 3, true, false)));
        assertEquals(1, global.firstPassCount());
    }

    private static GsAdmission admitted(long visitor, long round) {
        GsAdmission a = new GsAdmission();
        a.setVisitorId(visitor);
        a.setRoundId(round);
        a.setPassed(true);
        return a;
    }

    @Test
    @SuppressWarnings("unchecked")
    void failedPageUsesFullPassedHistoryAndRoundAdmission() {
        try (var stp = mockStatic(StpUtil.class); var tenant = mockStatic(TenantHelper.class)) {
            tenant.when(TenantHelper::getTenantId).thenReturn("123456");
            Page<GsExamAttempt> page = new Page<>(1, 4, 4);
            page.setRecords(List.of(
                submitted(1, 10L, 1, false, false),
                submitted(2, 10L, 1, false, false),
                submitted(2, 11L, 1, false, false),
                submitted(3, 10L, 1, false, true)));
            when(attempts.selectPage(any(Page.class), any())).thenReturn(page);
            when(attempts.selectList(any())).thenReturn(List.of(submitted(1, 10L, 2, true, false)));
            when(admissions.selectList(any())).thenReturn(List.of(admitted(2, 10L)));
            GsExamAttemptQueryBo query = new GsExamAttemptQueryBo();
            query.setPassed(false);
            var result = service.page(GsExamSpace.PROJECT, 6L, query, new PageQuery(4, 1));
            assertEquals(List.of(false, false, true, false),
                result.getRows().stream().map(GsExamAttemptVo::getCanReset).toList());
            assertEquals(4, result.getTotal());
        }
    }

    @Test
    void resetRejectsRoundAdmissionAndKeepsOtherRoundsIndependent() {
        try (var stp = mockStatic(StpUtil.class); var tenant = mockStatic(TenantHelper.class)) {
            tenant.when(TenantHelper::getTenantId).thenReturn("123456");
            GsExamResetBo bo = new GsExamResetBo();
            bo.setVisitorId(2L);
            bo.setRoundId(10L);
            when(admissions.selectList(any())).thenReturn(List.of(admitted(2, 10L)));
            assertThrows(ServiceException.class, () -> service.reset(GsExamSpace.PROJECT, 6L, bo));
            verify(admissions).lockKey("10:2");
            verify(attempts, never()).update(any(), any());

            bo.setRoundId(11L);
            when(admissions.selectList(any())).thenReturn(List.of());
            when(attempts.update(any(), any())).thenReturn(1);
            assertDoesNotThrow(() -> service.reset(GsExamSpace.PROJECT, 6L, bo));
        }
    }
}
