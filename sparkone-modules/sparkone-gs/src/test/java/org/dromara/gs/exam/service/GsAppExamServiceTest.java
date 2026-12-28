package org.dromara.gs.exam.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.dromara.common.core.enums.UserType;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.dispatch.service.GsAdmissionService;
import org.dromara.gs.exam.domain.GsExamAttempt;
import org.dromara.gs.exam.domain.GsExamMaterial;
import org.dromara.gs.exam.domain.GsExamMaterialView;
import org.dromara.gs.exam.domain.GsExamPaperVersion;
import org.dromara.gs.exam.domain.vo.GsAppExamPaperVo;
import org.dromara.gs.exam.domain.vo.GsAppExamResultVo;
import org.dromara.gs.exam.engine.ExamStates;
import org.dromara.gs.exam.mapper.GsExamAttemptMapper;
import org.dromara.gs.exam.mapper.GsExamMaterialViewMapper;
import org.dromara.gs.exam.mapper.GsExamPaperMapper;
import org.dromara.gs.exam.mapper.GsExamPaperVersionMapper;
import org.dromara.gs.invitation.domain.GsAdmission;
import org.dromara.gs.invitation.domain.GsInvitation;
import org.dromara.gs.invitation.mapper.GsAdmissionMapper;
import org.dromara.gs.invitation.mapper.GsInvitationMapper;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.round.GsRoundStatus;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.visitor.GsVisitorConstants;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.dromara.gs.visitor.mapper.GsVisitorMapper;
import org.dromara.system.mapper.SysTenantMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 访问员端考试：越权、答案保密、材料要求、交卷判分与通过后的动作
 */
@Tag("dev")
@Tag("prod")
class GsAppExamServiceTest {

    /** 与线上一致的 19 位雪花编号 */
    private static final Long ROUND = 2136313407673483266L;
    private static final String TARGET = ROUND.toString();

    private static final String QUESTIONS = """
        [{"key":"q1","kind":"single","title":"第一题","options":[{"value":"a","label":"甲"},{"value":"b","label":"乙"}],
          "answer":["a"],"score":1,"analysis":"解析一"},
         {"key":"q2","kind":"judge","title":"第二题","options":[{"value":"true","label":"正确"},{"value":"false","label":"错误"}],
          "answer":["false"],"score":1,"analysis":"解析二"}]""";

    private final GsExamPaperVersionMapper versions = mock(GsExamPaperVersionMapper.class);
    private final GsExamAttemptMapper attempts = mock(GsExamAttemptMapper.class);
    private final GsExamMaterialViewMapper views = mock(GsExamMaterialViewMapper.class);
    private final GsExamMaterialService materials = mock(GsExamMaterialService.class);
    private final GsRoundExamService roundExam = mock(GsRoundExamService.class);
    private final GsGlobalExamGate gate = mock(GsGlobalExamGate.class);
    private final GsAdmissionService admission = mock(GsAdmissionService.class);
    private final GsAdmissionMapper admissions = mock(GsAdmissionMapper.class);
    private final GsInvitationMapper invitations = mock(GsInvitationMapper.class);
    private final GsRoundMapper rounds = mock(GsRoundMapper.class);
    private final GsVisitorMapper visitors = mock(GsVisitorMapper.class);
    private final GsAppExamService service = new GsAppExamService(mock(GsExamPaperMapper.class), versions, attempts, views,
        materials, roundExam, gate, admission, admissions, invitations, rounds, visitors, mock(SysTenantMapper.class),
        mock(PlatformTransactionManager.class));
    private final GsExamPaperVersion version = new GsExamPaperVersion();
    private final GsRound round = new GsRound();
    private final GsVisitor visitor = new GsVisitor();
    private MockedStatic<LoginHelper> login;
    private MockedStatic<TenantHelper> tenant;

    @BeforeAll
    static void initTableInfo() {
        for (Class<?> c : List.of(GsExamAttempt.class, GsExamMaterialView.class, GsInvitation.class, GsAdmission.class, GsVisitor.class)) {
            TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), c);
        }
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), org.dromara.system.domain.SysTenant.class);
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void open() {
        login = mockStatic(LoginHelper.class);
        login.when(LoginHelper::isLogin).thenReturn(true);
        login.when(LoginHelper::getUserType).thenReturn(UserType.VISITOR);
        login.when(LoginHelper::getUserId).thenReturn(9L);
        tenant = mockStatic(TenantHelper.class);
        tenant.when(() -> TenantHelper.dynamic(anyString(), any(Supplier.class)))
            .thenAnswer(i -> ((Supplier<Object>) i.getArgument(1)).get());
        tenant.when(() -> TenantHelper.ignore(any(Supplier.class)))
            .thenAnswer(i -> ((Supplier<Object>) i.getArgument(0)).get());

        version.setVersionId(70L);
        version.setPaperId(7L);
        version.setVersionNo(1);
        version.setQuestions(QUESTIONS);
        version.setMaterials("[]");
        version.setPassRate(100);
        version.setMaxAttempts(0);
        version.setShuffle(false);
        when(versions.selectById(70L)).thenReturn(version);
        round.setRoundId(ROUND);
        round.setRoundName("第一轮");
        round.setStatus(GsRoundStatus.RUNNING);
        round.setAdmissionRequired(true);
        round.setExamVersionId(70L);
        when(rounds.selectById(ROUND)).thenReturn(round);
        when(rounds.selectOne(any(), eq(false))).thenReturn(round);
        visitor.setVisitorId(9L);
        visitor.setStatus(GsVisitorConstants.STATUS_NORMAL);
        visitor.setAuthStatus(GsVisitorConstants.AUTH_REGISTERED);
        when(visitors.selectById(9L)).thenReturn(visitor);
        when(attempts.update(isNull(), any(Wrapper.class))).thenReturn(1);
    }

    @AfterEach
    void close() {
        login.close();
        tenant.close();
    }

    private void invited() {
        GsInvitation inv = new GsInvitation();
        inv.setRoundId(ROUND);
        inv.setTenantId("123456");
        when(invitations.selectList(any())).thenReturn(List.of(inv));
    }

    private GsExamAttempt doing(Long roundId) {
        if (roundId != null) {
            invited();
        }
        GsExamAttempt a = new GsExamAttempt();
        a.setAttemptId(100L);
        a.setTenantId(roundId == null ? "000000" : "123456");
        a.setPaperId(7L);
        a.setVersionId(70L);
        a.setVisitorId(9L);
        a.setRoundId(roundId);
        a.setAttemptNo(1);
        a.setStatus(GsExamAttempt.DOING);
        a.setPassed(false);
        a.setVoided(false);
        when(attempts.selectOne(any())).thenReturn(a);
        when(attempts.selectById(100L)).thenReturn(a);
        return a;
    }

    @Test
    void withoutAcceptedInvitationTheExamDoesNotExist() {
        when(invitations.selectList(any())).thenReturn(List.of());
        assertThrows(ServiceException.class, () -> service.overview(TARGET));
        assertThrows(ServiceException.class, () -> service.start(TARGET));
        assertThrows(ServiceException.class, () -> service.overview("30 or 1=1"));
        assertThrows(ServiceException.class, () -> service.overview("99999999999999999999"));
        verify(attempts, never()).insert(any(GsExamAttempt.class));
    }

    @Test
    void finishedRoundOrRoundWithoutExamIsNotAvailable() {
        invited();
        round.setStatus(GsRoundStatus.FINISHED);
        assertThrows(ServiceException.class, () -> service.overview(TARGET));
        round.setStatus(GsRoundStatus.RUNNING);
        round.setExamVersionId(null);
        assertThrows(ServiceException.class, () -> service.overview(TARGET));
    }

    @Test
    void startCreatesAttemptWithoutLeakingAnswers() {
        invited();
        GsAppExamPaperVo paper = service.start(TARGET);
        ArgumentCaptor<GsExamAttempt> saved = ArgumentCaptor.forClass(GsExamAttempt.class);
        verify(attempts).insert(saved.capture());
        assertEquals(ROUND, saved.getValue().getRoundId());
        assertEquals(1, saved.getValue().getAttemptNo());
        assertEquals(TARGET, paper.target());
        String json = QuestionnaireJson.write(paper);
        assertFalse(json.contains("answer") || json.contains("解析") || json.contains("score"), json);
    }

    @Test
    void startRequiresAllMaterialsViewed() {
        invited();
        version.setMaterials("[501]");
        GsExamMaterial m = new GsExamMaterial();
        m.setMaterialId(501L);
        when(materials.listSaved(anyLong(), any())).thenReturn(List.of(m));
        assertTrue(assertThrows(ServiceException.class, () -> service.start(TARGET)).getMessage().contains("培训材料"));
        GsExamMaterialView view = new GsExamMaterialView();
        view.setMaterialId(501L);
        when(views.selectList(any())).thenReturn(List.of(view));
        assertNotNull(service.start(TARGET));
    }

    @Test
    void materialOutsideThePaperCannotBeOpened() {
        invited();
        version.setMaterials("[501]");
        assertThrows(ServiceException.class, () -> service.openMaterial(TARGET, 999L));
        verify(views, never()).insert(any(GsExamMaterialView.class));
    }

    @Test
    void openingDoesNotMarkViewedAndConfirmRequiresCurrentMaterial() {
        invited();
        version.setMaterials("[501]");
        GsExamMaterial material = new GsExamMaterial();
        material.setMaterialId(501L);
        when(materials.listSaved(anyLong(), any())).thenReturn(List.of(material));
        assertNotNull(service.openMaterial(TARGET, 501L));
        verify(views, never()).insert(any(GsExamMaterialView.class));
        assertThrows(ServiceException.class, () -> service.start(TARGET));
        assertThrows(ServiceException.class, () -> service.confirmMaterialViewed(TARGET, 999L));
        service.confirmMaterialViewed(TARGET, 501L);
        GsExamMaterialView view = new GsExamMaterialView();
        view.setMaterialId(501L);
        when(views.selectList(any())).thenReturn(List.of(view));
        service.confirmMaterialViewed(TARGET, 501L);
        verify(views).insert(any(GsExamMaterialView.class));
        assertNotNull(service.start(TARGET));
    }

    @Test
    void switchedPaperContinuesOriginalThenStartsNewPaperAfterFailure() {
        GsExamAttempt old = doing(ROUND);
        GsExamPaperVersion newVersion = new GsExamPaperVersion();
        newVersion.setVersionId(80L);
        newVersion.setPaperId(8L);
        newVersion.setQuestions(QUESTIONS);
        newVersion.setMaterials("[]");
        newVersion.setPassRate(80);
        newVersion.setMaxAttempts(2);
        when(versions.selectById(80L)).thenReturn(newVersion);
        round.setExamVersionId(80L);
        when(attempts.selectList(any())).thenReturn(List.of(old));
        assertEquals(ExamStates.DOING, service.overview(TARGET).getState());
        assertEquals(100, service.overview(TARGET).getPassRate());
        assertEquals(100L, service.start(TARGET).attemptId());
        assertEquals(100L, service.start(TARGET).attemptId());
        verify(attempts, never()).insert(any(GsExamAttempt.class));
        assertFalse(service.submit(100L, Map.of("q1", List.of("a"))).getPassed());
        assertEquals(ExamStates.TODO, service.overview(TARGET).getState());
        service.start(TARGET);
        ArgumentCaptor<GsExamAttempt> saved = ArgumentCaptor.forClass(GsExamAttempt.class);
        verify(attempts).insert(saved.capture());
        assertEquals(8L, saved.getValue().getPaperId());
        assertEquals(80L, saved.getValue().getVersionId());
        assertEquals(1, saved.getValue().getAttemptNo());
    }

    @Test
    void lostInvitationAndClosedRoundBlockUnsubmittedAttempt() {
        GsExamAttempt old = doing(ROUND);
        when(invitations.selectList(any())).thenReturn(List.of());
        assertThrows(ServiceException.class, () -> service.resume(100L));
        assertThrows(ServiceException.class, () -> service.submit(100L, Map.of()));
        verify(attempts, never()).update(isNull(), any(Wrapper.class));
        assertEquals(GsExamAttempt.DOING, old.getStatus());
        invited();
        round.setStatus(GsRoundStatus.FINISHED);
        assertThrows(ServiceException.class, () -> service.resume(100L));
        assertThrows(ServiceException.class, () -> service.submit(100L, Map.of()));
        round.setStatus(GsRoundStatus.RUNNING);
        assertNotNull(service.resume(100L));
        assertTrue(service.submit(100L, Map.of("q1", List.of("a"), "q2", List.of("false"))).getPassed());
        when(invitations.selectList(any())).thenReturn(List.of());
        assertTrue(service.submit(100L, Map.of()).getPassed());
        assertTrue(service.resultOf(100L).getPassed());
    }

    @Test
    void allEligibleRoundsAreReturnedAndSameRoundIsDeduplicated() {
        List<GsInvitation> list = new ArrayList<>();
        for (long n = 1; n <= 51; n++) {
            long id = ROUND + n;
            GsRound r = new GsRound();
            r.setRoundId(id);
            r.setAdmissionRequired(true);
            r.setStatus(GsRoundStatus.RUNNING);
            r.setExamVersionId(70L);
            when(rounds.selectById(id)).thenReturn(r);
            GsInvitation invitation = new GsInvitation();
            invitation.setRoundId(id);
            invitation.setTenantId("123456");
            list.add(invitation);
        }
        list.add(list.get(0));
        when(invitations.selectList(any())).thenReturn(list);
        assertEquals(51, service.list().size());
    }

    @Test
    void passedOrReusableRoundCannotStartAgain() {
        invited();
        when(roundExam.reusable(any(), any())).thenReturn(true);
        assertEquals(ExamStates.REUSABLE, service.overview(TARGET).getState());
        assertThrows(ServiceException.class, () -> service.start(TARGET));
        when(admissions.exists(any())).thenReturn(true);
        assertEquals(ExamStates.PASSED, service.overview(TARGET).getState());
        assertThrows(ServiceException.class, () -> service.start(TARGET));
    }

    @Test
    void failedSubmitGivesOnlyWrongQuestions() {
        doing(ROUND);
        GsAppExamResultVo r = service.submit(100L, Map.of("q1", List.of("a"), "q2", List.of("true")));
        assertFalse(r.getPassed());
        assertEquals(1, r.getScore());
        assertEquals(List.of(new GsAppExamResultVo.Wrong(2, "第二题")), r.getWrong());
        assertNull(r.getReview());
        verify(admission, never()).pass(any(), any(), any(), any());
    }

    @Test
    void passedProjectExamWritesAdmissionUnderSharedLock() {
        doing(ROUND);
        GsAppExamResultVo r = service.submit(100L, Map.of("q1", List.of("a"), "q2", List.of("false")));
        assertTrue(r.getPassed());
        assertEquals("解析一", r.getReview().get(0).analysis());
        verify(admissions).lockKey(TARGET + ":9");
        verify(admission).pass(ROUND, 9L, GsAdmissionService.SOURCE_EXAM, null);
        verify(visitors, never()).update(any(), any());
    }

    @Test
    void passedGlobalExamMarksVisitorOnly() {
        doing(null);
        assertEquals("global", service.submit(100L, Map.of("q1", List.of("a"), "q2", List.of("false"))).getTarget());
        verify(visitors).update(isNull(), any());
        verify(admission, never()).pass(any(), any(), any(), any());
    }

    @Test
    void repeatedSubmitReturnsFirstResult() {
        GsExamAttempt a = doing(ROUND);
        service.submit(100L, Map.of("q1", List.of("b")));
        assertEquals(GsExamAttempt.SUBMITTED, a.getStatus());
        GsAppExamResultVo again = service.submit(100L, Map.of("q1", List.of("a"), "q2", List.of("false")));
        assertFalse(again.getPassed());
        verify(attempts).update(isNull(), any(Wrapper.class));
        verify(admission, never()).pass(any(), any(), any(), any());
    }

    @Test
    void disabledVisitorCannotSubmit() {
        doing(ROUND);
        visitor.setStatus(GsVisitorConstants.STATUS_DISABLED);
        assertThrows(ServiceException.class, () -> service.submit(100L, Map.of("q1", List.of("a"), "q2", List.of("false"))));
        verify(attempts, never()).update(isNull(), any(Wrapper.class));
    }

    @Test
    void othersAttemptLooksMissing() {
        when(attempts.selectOne(any())).thenReturn(null);
        assertThrows(ServiceException.class, () -> service.resume(100L));
        assertThrows(ServiceException.class, () -> service.resultOf(100L));
        assertThrows(ServiceException.class, () -> service.submit(100L, Map.of()));
    }

    @Test
    void claimNeedsReuseCondition() {
        invited();
        assertThrows(ServiceException.class, () -> service.claim(TARGET));
        when(roundExam.applyReuse(round, 9L)).thenReturn(true);
        service.claim(TARGET);
        verify(admissions, org.mockito.Mockito.times(2)).lockKey(eq(TARGET + ":9"));
    }
}
