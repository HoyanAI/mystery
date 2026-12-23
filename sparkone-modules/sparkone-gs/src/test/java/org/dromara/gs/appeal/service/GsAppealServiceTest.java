package org.dromara.gs.appeal.service;

import cn.dev33.satoken.stp.StpUtil;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.core.service.UserService;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.answer.GsAnswerLayer;
import org.dromara.gs.answer.domain.GsAnswerItem;
import org.dromara.gs.answer.domain.GsAnswerSheet;
import org.dromara.gs.answer.mapper.GsAnswerItemMapper;
import org.dromara.gs.appeal.domain.GsAppeal;
import org.dromara.gs.appeal.domain.bo.GsAppealAdjustBo;
import org.dromara.gs.appeal.domain.bo.GsAppealCloseBo;
import org.dromara.gs.appeal.domain.bo.GsAppealNoteBo;
import org.dromara.gs.appeal.domain.bo.GsAppealSubmitBo;
import org.dromara.gs.appeal.domain.vo.GsAppealDetailVo;
import org.dromara.gs.appeal.domain.vo.GsAppealPreviewVo;
import org.dromara.gs.appeal.domain.vo.GsAppealVo;
import org.dromara.gs.appeal.mapper.GsAppealMapper;
import org.dromara.gs.audit.domain.GsAuditLog;
import org.dromara.gs.audit.mapper.GsAuditLogMapper;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.customer.domain.GsCustomerProfile;
import org.dromara.gs.customer.mapper.GsCustomerProfileMapper;
import org.dromara.gs.mail.service.GsNotifyService;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchemaParser;
import org.dromara.gs.report.domain.vo.GsReportDetailVo;
import org.dromara.gs.report.service.GsReportAccess;
import org.dromara.gs.review.domain.GsReportVersion;
import org.dromara.gs.review.mapper.GsReportVersionMapper;
import org.dromara.gs.review.service.GsReportVersionWriter;
import org.dromara.gs.review.service.GsReviewData;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.domain.vo.GsRoundOptionVo;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsTask;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.dao.DuplicateKeyException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 申诉服务：发起条件、状态流转与身份、改分（申诉层、新报告版本、重算）、预览不写库、报告详情里的申诉信息
 */
@Tag("dev")
@Tag("prod")
class GsAppealServiceTest {

    private static final String SCHEMA = """
        [{"type":"gsModule","field":"m_1","title":"模块","children":[
          {"type":"radio","field":"q_a","title":"A","options":[{"label":"是","value":"o1","score":10},{"label":"否","value":"o2","score":0}],
           "gs":{"kind":"single","score":10,"required":true,"scoreSource":"visitor","jumps":{"o2":"q_c"}}},
          {"type":"input","field":"q_b","title":"B","gs":{"kind":"text","score":10,"required":true,"scoreSource":"ai"}},
          {"type":"input","field":"q_c","title":"C","gs":{"kind":"text","score":20,"required":true,"scoreSource":"ck"}}
        ]}]
        """;

    private static final GsReportAccess.Scope STAFF = new GsReportAccess.Scope(null, true, true);
    private static final GsReportAccess.Scope CLIENT = new GsReportAccess.Scope(Set.of(1L), false, true);

    @BeforeAll
    static void initTableInfo() {
        com.baomidou.mybatisplus.core.MybatisConfiguration cfg = new com.baomidou.mybatisplus.core.MybatisConfiguration();
        org.apache.ibatis.builder.MapperBuilderAssistant a = new org.apache.ibatis.builder.MapperBuilderAssistant(cfg, "");
        for (Class<?> c : new Class<?>[] {GsAppeal.class, GsAnswerItem.class, GsReportVersion.class, GsTask.class, GsAuditLog.class}) {
            com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(a, c);
        }
    }

    private final GsAppealMapper appealMapper = mock(GsAppealMapper.class);
    private final GsReportAccess access = mock(GsReportAccess.class);
    private final GsReviewData data = mock(GsReviewData.class);
    private final GsReportVersionMapper reportMapper = mock(GsReportVersionMapper.class);
    private final GsAnswerItemMapper itemMapper = mock(GsAnswerItemMapper.class);
    private final GsCustomerProfileMapper profileMapper = mock(GsCustomerProfileMapper.class);
    private final GsAuditLogService auditLogService = mock(GsAuditLogService.class);
    private final GsAuditLogMapper auditLogMapper = mock(GsAuditLogMapper.class);
    private final GsNotifyService notifyService = mock(GsNotifyService.class);
    private final UserService userService = mock(UserService.class);
    private GsAppealService service;

    private final List<GsAnswerItem> items = new ArrayList<>();
    private MockedStatic<LoginHelper> login;
    private MockedStatic<StpUtil> stp;
    private MockedStatic<TenantHelper> tenant;

    @Test
    void appealRoundOptionsUseTheSameStoreScopeAsAppealsAndShortCircuitEmptyScope() {
        when(access.scope()).thenReturn(CLIENT);
        when(appealMapper.selectRoundOptions(any(), eq(Set.of(1L)), eq("%甲%"))).thenAnswer(invocation -> {
            com.baomidou.mybatisplus.extension.plugins.pagination.Page<GsRoundOptionVo> page = invocation.getArgument(0);
            return page.setRecords(List.of(new GsRoundOptionVo(5L, "甲轮"))).setTotal(1);
        });
        assertEquals(List.of(new GsRoundOptionVo(5L, "甲轮")), service.roundOptions("甲", new PageQuery(10, 1)).getRows());

        when(access.scope()).thenReturn(new GsReportAccess.Scope(Set.of(), false, false));
        assertTrue(service.roundOptions(null, new PageQuery(10, 1)).getRows().isEmpty());
        verify(appealMapper, never()).selectRoundOptions(any(), eq(Set.of()), any());
    }

    @BeforeEach
    void setUp() {
        login = org.mockito.Mockito.mockStatic(LoginHelper.class);
        login.when(LoginHelper::getUserId).thenReturn(5L);
        stp = org.mockito.Mockito.mockStatic(StpUtil.class);
        stp.when(() -> StpUtil.hasPermission(anyString())).thenReturn(true);
        tenant = org.mockito.Mockito.mockStatic(TenantHelper.class);
        service = new GsAppealService(appealMapper, access, data, new GsReportVersionWriter(data, reportMapper), reportMapper,
            itemMapper, profileMapper, auditLogService, auditLogMapper, notifyService, userService);

        GsRound round = new GsRound();
        round.setRoundId(5L);
        round.setConfigSnapshot("{\"appealWindowDays\":7,\"passLine\":80}");
        when(data.roundOf(any())).thenReturn(round);
        when(data.roundOfId(any())).thenReturn(round);
        GsAnswerSheet sheet = new GsAnswerSheet();
        sheet.setSheetId(9L);
        when(data.sheetOf(any())).thenReturn(sheet);
        when(data.version(7L)).thenReturn(new GsReviewData.VersionInfo(7L,
            QuestionnaireSchemaParser.parse(QuestionnaireJson.read(SCHEMA)), "pass_rate"));
        when(data.itemsBySheet(any())).thenAnswer(inv -> Map.of(9L, items));
        when(data.lockTask(100L)).thenAnswer(inv -> task());
        when(data.requireTask(100L)).thenAnswer(inv -> task());
        items.add(item("q_a", GsAnswerLayer.VISITOR, "\"o1\"", null));
        items.add(item("q_b", GsAnswerLayer.VISITOR, "\"文本B\"", null));
        items.add(item("q_b", GsAnswerLayer.AI, "{\"judged\":8}", "ok"));
        items.add(item("q_c", GsAnswerLayer.VISITOR, "\"文本C\"", null));
        items.add(item("q_c", GsAnswerLayer.CK, "{\"judged\":15}", null));

        when(appealMapper.update(isNull(), any())).thenReturn(1);
        when(itemMapper.insert(any(GsAnswerItem.class))).thenAnswer(inv -> {
            items.add(inv.getArgument(0));
            return 1;
        });
        GsReportVersion v1 = new GsReportVersion();
        v1.setVersionNo(1);
        v1.setTotal(new BigDecimal("80"));
        v1.setModuleScores("{\"m_1\":80}");
        v1.setQuestionScores("{\"q_a\":10,\"q_b\":7,\"q_c\":15}");
        when(reportMapper.selectOne(any(), eq(false))).thenReturn(v1);
        when(reportMapper.selectList(any())).thenReturn(List.of(v1));
        when(auditLogMapper.selectList(any())).thenReturn(List.of());
        when(access.scope()).thenReturn(STAFF);
        when(access.requireReleasedTask(any(), any())).thenAnswer(inv -> task());
    }

    @AfterEach
    void tearDown() {
        login.close();
        stp.close();
        tenant.close();
    }

    private static GsAnswerItem item(String key, String layer, String json, String judgeStatus) {
        GsAnswerItem it = new GsAnswerItem();
        it.setItemId((long) key.hashCode() + layer.hashCode());
        it.setQuestionKey(key);
        it.setLayer(layer);
        it.setValue(json);
        it.setJudgeStatus(judgeStatus);
        it.setUpdateTime(new Date());
        return it;
    }

    private static GsTask task() {
        GsTask t = new GsTask();
        t.setTaskId(100L);
        t.setTenantId("100001");
        t.setRoundId(5L);
        t.setStoreId(1L);
        t.setStoreCode("S001");
        t.setStoreName("一号店");
        t.setVersionId(7L);
        t.setVisitorId(33L);
        t.setStatus(GsTaskStatus.RELEASED);
        t.setReleasedTime(new Date(System.currentTimeMillis() - 24L * 3600 * 1000));
        return t;
    }

    private static GsAppeal appeal(String status) {
        GsAppeal a = new GsAppeal();
        a.setAppealId(500L);
        a.setTaskId(100L);
        a.setRoundId(5L);
        a.setStoreId(1L);
        a.setStatus(status);
        a.setSubmitter(5L);
        a.setSubmitTime(new Date());
        a.setReportVersionNo(1);
        return a;
    }

    private void givenAppeal(String status) {
        when(appealMapper.selectById(500L)).thenReturn(appeal(status));
    }

    private static GsAppealAdjustBo adjustBo(String note, String key, String judged, Object value) {
        GsAppealAdjustBo bo = new GsAppealAdjustBo();
        bo.setNote(note);
        GsAppealAdjustBo.Item i = new GsAppealAdjustBo.Item();
        i.setQuestionKey(key);
        i.setJudged(judged == null ? null : new BigDecimal(judged));
        i.setValue(value);
        bo.setItems(List.of(i));
        return bo;
    }

    // ------------------------------------------------------------ 发起

    @Test
    void staffCannotSubmit() {
        GsAppealSubmitBo bo = new GsAppealSubmitBo();
        bo.setTaskId(100L);
        bo.setContent("有异议");
        ServiceException e = assertThrows(ServiceException.class, () -> service.submit(bo));
        assertEquals("仅客户账号可以发起申诉", e.getMessage());
        verify(appealMapper, never()).insert(any(GsAppeal.class));
    }

    @Test
    void customerSubmitsWithinWindow() {
        when(access.scope()).thenReturn(CLIENT);
        GsAppealSubmitBo bo = new GsAppealSubmitBo();
        bo.setTaskId(100L);
        bo.setContent("  第 3 题评分有误  ");
        GsAppealVo vo = service.submit(bo);
        ArgumentCaptor<GsAppeal> cap = ArgumentCaptor.forClass(GsAppeal.class);
        verify(appealMapper).insert(cap.capture());
        GsAppeal a = cap.getValue();
        assertEquals("submitted", a.getStatus());
        assertEquals("第 3 题评分有误", a.getContent());
        assertEquals(1, a.getReportVersionNo());
        assertEquals(5L, a.getSubmitter());
        assertEquals("100001", a.getTenantId());
        assertEquals("S001", a.getStoreCode());
        assertEquals("submitted", vo.getStatus());
        verify(auditLogService).record(anyString(), any(), anyString(), any(), any(), any());
    }

    @Test
    void submitRejectedWhenWindowPassedOrNoPermissionOrDuplicate() {
        when(access.scope()).thenReturn(CLIENT);
        GsAppealSubmitBo bo = new GsAppealSubmitBo();
        bo.setTaskId(100L);
        bo.setContent("x");
        // 窗口 0 天，放行于昨天
        GsRound closed = new GsRound();
        closed.setConfigSnapshot("{\"appealWindowDays\":0}");
        when(data.roundOf(any())).thenReturn(closed);
        assertEquals("已超过申诉期", assertThrows(ServiceException.class, () -> service.submit(bo)).getMessage());
        verify(appealMapper, never()).insert(any(GsAppeal.class));

        // 资料里关闭了申诉权限
        GsRound open = new GsRound();
        open.setConfigSnapshot("{\"appealWindowDays\":7}");
        when(data.roundOf(any())).thenReturn(open);
        GsCustomerProfile p = new GsCustomerProfile();
        p.setAppealAllowed("0");
        when(profileMapper.selectById(5L)).thenReturn(p);
        assertEquals("没有发起申诉的权限", assertThrows(ServiceException.class, () -> service.submit(bo)).getMessage());

        // 并发提交由唯一索引兜底
        p.setAppealAllowed("1");
        when(appealMapper.insert(any(GsAppeal.class))).thenThrow(new DuplicateKeyException("uk_gs_appeal_open"));
        assertEquals("该报告已有未关闭的申诉", assertThrows(ServiceException.class, () -> service.submit(bo)).getMessage());

        // 已有未关闭申诉时直接拒绝
        when(appealMapper.selectOne(any(), anyBoolean())).thenReturn(appeal("pending_am"));
        assertEquals("该报告已有未关闭的申诉", assertThrows(ServiceException.class, () -> service.submit(bo)).getMessage());
    }

    @Test
    void submitHidesUnreleasedOrUnauthorizedTask() {
        when(access.scope()).thenReturn(CLIENT);
        when(access.requireReleasedTask(any(), any())).thenThrow(new ServiceException(GsReportAccess.NOT_FOUND));
        GsAppealSubmitBo bo = new GsAppealSubmitBo();
        bo.setTaskId(100L);
        bo.setContent("x");
        assertEquals("报告不存在", assertThrows(ServiceException.class, () -> service.submit(bo)).getMessage());
        verify(appealMapper, never()).insert(any(GsAppeal.class));
    }

    @Test
    void submitWithoutPermissionCode() {
        when(access.scope()).thenReturn(CLIENT);
        stp.when(() -> StpUtil.hasPermission("gs:appeal:submit")).thenReturn(false);
        GsAppealSubmitBo bo = new GsAppealSubmitBo();
        bo.setTaskId(100L);
        bo.setContent("x");
        assertEquals("没有发起申诉的权限", assertThrows(ServiceException.class, () -> service.submit(bo)).getMessage());
    }

    // ------------------------------------------------------------ 流转与身份

    @Test
    void staffWalksThroughAcceptCheckReject() {
        givenAppeal("submitted");
        service.accept(500L);
        givenAppeal("ops_checking");
        GsAppealNoteBo note = new GsAppealNoteBo();
        service.check(500L, note);
        givenAppeal("pending_am");
        GsAppealNoteBo reason = new GsAppealNoteBo();
        reason.setNote("评分依据充分");
        service.reject(500L, reason);
        verify(appealMapper, org.mockito.Mockito.times(3)).update(isNull(), any());
        verify(auditLogService, org.mockito.Mockito.times(3)).record(anyString(), any(), anyString(), any(), any(), any());
        verify(notifyService).appealDecided(any(), any(), any(), org.mockito.ArgumentMatchers.eq(false), anyString(), any(), any());
    }

    @Test
    void rejectNeedsReasonAndRightStatus() {
        givenAppeal("pending_am");
        assertThrows(ServiceException.class, () -> service.reject(500L, new GsAppealNoteBo()));
        givenAppeal("ops_checking");
        GsAppealNoteBo n = new GsAppealNoteBo();
        n.setNote("x");
        assertThrows(ServiceException.class, () -> service.reject(500L, n));
        verify(appealMapper, never()).update(any(), any());
    }

    @Test
    void staleTransitionReportsStatusChanged() {
        givenAppeal("submitted");
        when(appealMapper.update(isNull(), any())).thenReturn(0);
        ServiceException e = assertThrows(ServiceException.class, () -> service.accept(500L));
        assertEquals("状态已变化，请刷新", e.getMessage());
        verify(auditLogService, never()).record(anyString(), any(), anyString(), any(), any(), any());
    }

    @Test
    void customerCannotDoStaffActionsAndViceVersa() {
        when(access.scope()).thenReturn(CLIENT);
        givenAppeal("submitted");
        assertEquals("仅员工可以执行该操作", assertThrows(ServiceException.class, () -> service.accept(500L)).getMessage());
        GsAppealCloseBo close = new GsAppealCloseBo();
        close.setReason("x");
        assertThrows(ServiceException.class, () -> service.closeByStaff(500L, close));
        assertThrows(ServiceException.class, () -> service.adjust(500L, adjustBo("n", "q_b", "9", null)));
        assertThrows(ServiceException.class, () -> service.preview(500L, adjustBo("n", "q_b", "9", null)));
        verify(appealMapper, never()).update(any(), any());

        when(access.scope()).thenReturn(STAFF);
        assertEquals("仅客户账号可以执行该操作", assertThrows(ServiceException.class, () -> service.withdraw(500L)).getMessage());
        givenAppeal("adjusted");
        assertEquals("仅客户账号可以执行该操作", assertThrows(ServiceException.class, () -> service.confirm(500L)).getMessage());
    }

    @Test
    void customerWithdrawAndConfirmCloseWithReasons() {
        when(access.scope()).thenReturn(CLIENT);
        givenAppeal("ops_checking");
        service.withdraw(500L);
        ArgumentCaptor<String> reason = ArgumentCaptor.forClass(String.class);
        verify(auditLogService).record(anyString(), any(), org.mockito.ArgumentMatchers.eq("withdraw"), any(), any(), reason.capture());
        assertEquals("客户撤回", reason.getValue());
        givenAppeal("pending_am");
        assertThrows(ServiceException.class, () -> service.withdraw(500L));
        givenAppeal("rejected");
        service.confirm(500L);
        verify(auditLogService).record(anyString(), any(), org.mockito.ArgumentMatchers.eq("confirm"), any(), any(), org.mockito.ArgumentMatchers.eq("客户确认结案"));
    }

    @Test
    void customerCannotSeeOtherStoreAppeal() {
        when(access.scope()).thenReturn(new GsReportAccess.Scope(Set.of(2L), false, true));
        givenAppeal("submitted");
        assertEquals("申诉不存在", assertThrows(ServiceException.class, () -> service.withdraw(500L)).getMessage());
        assertEquals("申诉不存在", assertThrows(ServiceException.class, () -> service.detail(500L)).getMessage());
        when(access.scope()).thenReturn(new GsReportAccess.Scope(Set.of(), false, true));
        assertEquals("申诉不存在", assertThrows(ServiceException.class, () -> service.detail(500L)).getMessage());
    }

    @Test
    void staffCloseNeedsReasonAndOpenStatus() {
        GsAppealCloseBo blank = new GsAppealCloseBo();
        blank.setReason("  ");
        givenAppeal("pending_am");
        assertThrows(ServiceException.class, () -> service.closeByStaff(500L, blank));
        GsAppealCloseBo ok = new GsAppealCloseBo();
        ok.setReason("重复申诉");
        service.closeByStaff(500L, ok);
        givenAppeal("closed");
        assertThrows(ServiceException.class, () -> service.closeByStaff(500L, ok));
    }

    // ------------------------------------------------------------ 预览与改分

    @Test
    void previewComputesNewScoreWithoutWriting() {
        givenAppeal("pending_am");
        GsAppealPreviewVo vo = service.preview(500L, adjustBo(null, "q_b", "10", null));
        // 原分取已发布报告，调整后的分数按当前规则计算。
        assertEquals(0, new BigDecimal("80").compareTo(vo.getCurrentTotal()));
        assertEquals(0, new BigDecimal("87.5").compareTo(vo.getTotal()));
        assertTrue(vo.getPassed());
        GsAppealPreviewVo.QuestionRow b = vo.getQuestions().stream().filter(q -> "q_b".equals(q.getQuestionKey())).findFirst().orElseThrow();
        assertEquals(7.0, b.getCurrentEarned(), 1e-9);
        assertEquals(10.0, b.getEarned(), 1e-9);
        assertTrue(b.getChanged());
        assertEquals(1, vo.getModules().size());
        assertEquals(0, new BigDecimal("80").compareTo(vo.getModules().getFirst().getCurrentScore()));
        verify(itemMapper, never()).insert(any(GsAnswerItem.class));
        verify(itemMapper, never()).update(any(), any());
        verify(reportMapper, never()).insert(any(GsReportVersion.class));
        verify(appealMapper, never()).update(any(), any());
        verify(auditLogService, never()).record(anyString(), any(), anyString(), any(), any(), any());
        assertEquals(5, items.size());
    }

    @Test
    void previewRequiresPendingAmAndValidItems() {
        givenAppeal("ops_checking");
        assertThrows(ServiceException.class, () -> service.preview(500L, adjustBo(null, "q_b", "10", null)));
        givenAppeal("pending_am");
        assertThrows(ServiceException.class, () -> service.preview(500L, adjustBo(null, "q_b", "11", null)));
        assertThrows(ServiceException.class, () -> service.preview(500L, adjustBo(null, "q_a", "5", null)));
    }

    @Test
    void adjustWritesAppealLayerAndInsertsNewVersion() {
        givenAppeal("pending_am");
        GsAppealDetailVo detail = service.adjust(500L, adjustBo("核实后上调", "q_b", "10", null));
        ArgumentCaptor<GsAnswerItem> layer = ArgumentCaptor.forClass(GsAnswerItem.class);
        verify(itemMapper).insert(layer.capture());
        assertEquals(GsAnswerLayer.APPEAL, layer.getValue().getLayer());
        assertEquals("q_b", layer.getValue().getQuestionKey());
        assertEquals(9L, layer.getValue().getSheetId());
        assertEquals(100L, layer.getValue().getTaskId());
        assertEquals(5L, layer.getValue().getOperator());
        assertTrue(layer.getValue().getValue().contains("\"judged\":10"), layer.getValue().getValue());

        ArgumentCaptor<GsReportVersion> report = ArgumentCaptor.forClass(GsReportVersion.class);
        verify(reportMapper).insert(report.capture());
        GsReportVersion v = report.getValue();
        assertEquals(2, v.getVersionNo());
        assertEquals("appeal", v.getSource());
        assertEquals(500L, v.getAppealId());
        assertEquals(100L, v.getTaskId());
        assertEquals(7L, v.getVersionId());
        assertEquals(0, new BigDecimal("87.50").compareTo(v.getTotal()));
        assertTrue(v.getAnswers().contains("appeal"));
        // 工单两次更新：占位与转移；审计 adjust；通知
        verify(appealMapper, org.mockito.Mockito.times(2)).update(isNull(), any());
        verify(auditLogService).record(anyString(), any(), org.mockito.ArgumentMatchers.eq("adjust"), any(), any(), org.mockito.ArgumentMatchers.eq("核实后上调"));
        verify(notifyService).appealDecided(any(), any(), any(), org.mockito.ArgumentMatchers.eq(true), anyString(), any(), org.mockito.ArgumentMatchers.eq(2));
        assertNotNull(detail);
        assertTrue(detail.getAdjustable() != null && !detail.getAdjustable().isEmpty());
        GsAppealDetailVo.QuestionRow qb = detail.getAdjustable().stream().filter(q -> "q_b".equals(q.getQuestionKey())).findFirst().orElseThrow();
        assertTrue(qb.getAppealAdjusted());
        assertEquals(GsAnswerLayer.APPEAL, qb.getLayer());
    }

    @Test
    void adjustUpdatesExistingAppealLayerInsteadOfInserting() {
        GsAnswerItem existing = item("q_c", GsAnswerLayer.APPEAL, "{\"judged\":12}", null);
        existing.setItemId(8888L);
        items.add(existing);
        givenAppeal("pending_am");
        service.adjust(500L, adjustBo("再调整", "q_c", null, "修正文本"));
        verify(itemMapper, never()).insert(any(GsAnswerItem.class));
        verify(itemMapper).update(isNull(), any());
        verify(reportMapper).insert(any(GsReportVersion.class));
    }

    @Test
    void adjustRequiresNoteStatusAndComplete() {
        givenAppeal("pending_am");
        assertThrows(ServiceException.class, () -> service.adjust(500L, adjustBo(" ", "q_b", "9", null)));
        givenAppeal("rejected");
        assertThrows(ServiceException.class, () -> service.adjust(500L, adjustBo("n", "q_b", "9", null)));
        verify(reportMapper, never()).insert(any(GsReportVersion.class));
        verify(itemMapper, never()).insert(any(GsAnswerItem.class));
    }

    @Test
    void adjustStaleAtClaimWritesNothing() {
        givenAppeal("pending_am");
        when(appealMapper.update(isNull(), any())).thenReturn(0);
        assertEquals("状态已变化，请刷新",
            assertThrows(ServiceException.class, () -> service.adjust(500L, adjustBo("n", "q_b", "9", null))).getMessage());
        verify(itemMapper, never()).insert(any(GsAnswerItem.class));
        verify(reportMapper, never()).insert(any(GsReportVersion.class));
        verify(data, never()).lockTask(any());
    }

    @Test
    void adjustThatLeavesJudgeQuestionWithoutValueFails() {
        // 访问员答 o2 跳过 q_b；申诉改成 o1 后 q_b 需要判定但没有 → 报错，不生成版本
        items.removeIf(i -> "q_a".equals(i.getQuestionKey()));
        items.add(item("q_a", GsAnswerLayer.VISITOR, "\"o2\"", null));
        items.removeIf(i -> "q_b".equals(i.getQuestionKey()) && GsAnswerLayer.AI.equals(i.getLayer()));
        givenAppeal("pending_am");
        ServiceException e = assertThrows(ServiceException.class, () -> service.adjust(500L, adjustBo("n", "q_a", null, "o1")));
        assertTrue(e.getMessage().contains("「B」"), e.getMessage());
        verify(reportMapper, never()).insert(any(GsReportVersion.class));
    }

    @Test
    void adjustVersionConflictIsReported() {
        givenAppeal("pending_am");
        when(reportMapper.insert(any(GsReportVersion.class))).thenThrow(new DuplicateKeyException("uk_gs_report_version"));
        assertEquals("报告版本冲突，请重试",
            assertThrows(ServiceException.class, () -> service.adjust(500L, adjustBo("n", "q_b", "9", null))).getMessage());
    }

    // ------------------------------------------------------------ 详情与报告里的申诉信息

    @Test
    void detailActionsDependOnActorAndHideAdjustableFromCustomer() {
        givenAppeal("pending_am");
        GsAppealDetailVo staff = service.detail(500L);
        assertEquals(List.of("reject", "adjust", "close"), staff.getActions());
        assertNotNull(staff.getAdjustable());
        assertEquals(3, staff.getAdjustable().size());
        GsAppealDetailVo.QuestionRow qa = staff.getAdjustable().get(0);
        assertEquals("q_a", qa.getQuestionKey());
        assertFalse(qa.getJudgeEditable());
        assertTrue(qa.getValueEditable());
        assertEquals(2, qa.getOptions().size());

        when(access.scope()).thenReturn(CLIENT);
        GsAppealDetailVo client = service.detail(500L);
        assertEquals(List.of(), client.getActions());
        assertNull(client.getAdjustable());
        assertNull(client.getDecidedBy());
        assertNull(client.getOpsBy());
    }

    @Test
    void customerSeesNotesAndCustomerLogsMaskStaffNames() {
        GsAppeal a = appeal("adjusted");
        a.setOpsNote("核查通过");
        a.setOpsTime(new Date());
        a.setDecisionNote("上调 2 分");
        a.setDecidedBy(9L);
        when(appealMapper.selectById(500L)).thenReturn(a);
        GsAuditLog staffLog = new GsAuditLog();
        staffLog.setAction("adjust");
        staffLog.setOperator(9L);
        staffLog.setBeforeValue("{\"status\":\"pending_am\"}");
        staffLog.setAfterValue("{\"status\":\"adjusted\"}");
        staffLog.setReason("上调 2 分");
        GsAuditLog own = new GsAuditLog();
        own.setAction("submit");
        own.setOperator(5L);
        own.setAfterValue("{\"status\":\"submitted\"}");
        GsAuditLog checkLog = new GsAuditLog();
        checkLog.setAction("check");
        checkLog.setOperator(9L);
        checkLog.setReason("内部核查备注");
        when(auditLogMapper.selectList(any())).thenReturn(List.of(own, checkLog, staffLog));
        when(access.scope()).thenReturn(CLIENT);
        GsAppealDetailVo vo = service.detail(500L);
        // 核查备注是内部记录，客户看不到；裁定说明对客户透明
        assertNull(vo.getOpsNote());
        assertNull(vo.getOpsTime());
        assertNull(vo.getLogs().get(1).getReason());
        assertEquals("上调 2 分", vo.getDecisionNote());
        assertEquals("上调 2 分", vo.getLogs().get(2).getReason());
        when(access.scope()).thenReturn(STAFF);
        GsAppealDetailVo staffView = service.detail(500L);
        assertEquals("核查通过", staffView.getOpsNote());
        assertEquals("内部核查备注", staffView.getLogs().get(1).getReason());
        when(access.scope()).thenReturn(CLIENT);
        assertNull(vo.getDecidedBy());
        assertEquals("平台", vo.getLogs().get(2).getOperatorName());
        assertEquals("pending_am", vo.getLogs().get(2).getFromStatus());
        assertEquals("adjusted", vo.getLogs().get(2).getToStatus());
        assertNotNull(vo.getLogs().get(0).getOperatorName());
        assertNotEquals("平台", vo.getLogs().get(0).getOperatorName());
        assertEquals(List.of("confirm"), vo.getActions());
    }

    @Test
    void onlySubmitterCanWithdrawOrConfirm() {
        when(access.scope()).thenReturn(CLIENT);
        GsAppeal other = appeal("submitted");
        other.setSubmitter(99L);
        when(appealMapper.selectById(500L)).thenReturn(other);
        assertEquals("仅申诉发起人可以执行该操作", assertThrows(ServiceException.class, () -> service.withdraw(500L)).getMessage());
        assertEquals(List.of(), service.detail(500L).getActions());
        other.setStatus("adjusted");
        assertEquals("仅申诉发起人可以执行该操作", assertThrows(ServiceException.class, () -> service.confirm(500L)).getMessage());
        assertEquals(List.of(), service.detail(500L).getActions());
        verify(appealMapper, never()).update(any(), any());
        // 员工视图不受发起人限制
        when(access.scope()).thenReturn(STAFF);
        assertTrue(service.detail(500L).getActions().contains("close"));
    }

    @Test
    void adjustItemWithoutContentNamesTheIndex() {
        givenAppeal("pending_am");
        GsAppealAdjustBo bo = adjustBo("n", "q_b", "9", null);
        GsAppealAdjustBo.Item empty = new GsAppealAdjustBo.Item();
        empty.setQuestionKey("q_c");
        bo.setItems(List.of(bo.getItems().get(0), empty));
        assertEquals("第 2 项没有填写调整内容", assertThrows(ServiceException.class, () -> service.adjust(500L, bo)).getMessage());
        GsAppealAdjustBo none = adjustBo("n", "q_b", "9", null);
        none.setItems(List.of());
        assertEquals("请至少调整一题", assertThrows(ServiceException.class, () -> service.adjust(500L, none)).getMessage());
        verify(reportMapper, never()).insert(any(GsReportVersion.class));
    }

    private static void assertNotEquals(Object a, Object b) {
        org.junit.jupiter.api.Assertions.assertNotEquals(a, b);
    }

    @Test
    void reportInfoForStaffStillShowsOpenAppeal() {
        when(appealMapper.selectOne(any(), anyBoolean())).thenReturn(appeal("ops_checking"));
        GsReportDetailVo.AppealInfo info = service.reportInfo(task(), data.roundOf(task()), STAFF);
        assertFalse(info.getCanAppeal());
        assertEquals("仅客户账号可以发起申诉", info.getReason());
        assertEquals(500L, info.getOpenAppealId());
        assertEquals("ops_checking", info.getOpenStatus());
        assertNotNull(info.getWindowEnd());
    }

    @Test
    void reportInfoForCustomerCases() {
        GsReportDetailVo.AppealInfo ok = service.reportInfo(task(), data.roundOf(task()), CLIENT);
        assertTrue(ok.getCanAppeal());
        assertNull(ok.getReason());
        assertNull(ok.getOpenAppealId());
        assertNotNull(ok.getWindowEnd());

        when(appealMapper.selectOne(any(), anyBoolean())).thenReturn(appeal("rejected"));
        GsReportDetailVo.AppealInfo open = service.reportInfo(task(), data.roundOf(task()), CLIENT);
        assertFalse(open.getCanAppeal());
        assertEquals("该报告已有未关闭的申诉", open.getReason());
        assertEquals("rejected", open.getOpenStatus());

        when(appealMapper.selectOne(any(), anyBoolean())).thenReturn(null);
        GsRound shortWindow = new GsRound();
        shortWindow.setConfigSnapshot("{\"appealWindowDays\":0}");
        GsReportDetailVo.AppealInfo late = service.reportInfo(task(), shortWindow, CLIENT);
        assertEquals("已超过申诉期", late.getReason());

        stp.when(() -> StpUtil.hasPermission("gs:appeal:submit")).thenReturn(false);
        assertEquals("没有发起申诉的权限", service.reportInfo(task(), data.roundOf(task()), CLIENT).getReason());
    }
}
