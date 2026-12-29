package org.dromara.gs.settlement.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.answer.domain.GsAnswerSheet;
import org.dromara.gs.answer.mapper.GsAnswerSheetMapper;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.review.domain.GsSettlementItem;
import org.dromara.gs.review.mapper.GsSettlementItemMapper;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.settlement.domain.GsSettlementBatch;
import org.dromara.gs.settlement.domain.bo.GsBatchBo;
import org.dromara.gs.settlement.domain.bo.GsBatchQueryBo;
import org.dromara.gs.settlement.domain.bo.GsCompensationBo;
import org.dromara.gs.settlement.mapper.GsSettlementBatchMapper;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.dromara.gs.visitor.mapper.GsVisitorMapper;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 补偿校验与批次生成的边界（不连库）
 */
@Tag("dev")
@Tag("prod")
class GsSettlementServiceTest {

    private final GsSettlementItemMapper itemMapper = mock(GsSettlementItemMapper.class);
    private final GsSettlementBatchMapper batchMapper = mock(GsSettlementBatchMapper.class);
    private final GsTaskMapper taskMapper = mock(GsTaskMapper.class);
    private final GsRoundMapper roundMapper = mock(GsRoundMapper.class);
    private final GsVisitorMapper visitorMapper = mock(GsVisitorMapper.class);
    private final GsAuditLogService audit = mock(GsAuditLogService.class);
    private final GsAnswerSheetMapper sheetMapper = mock(GsAnswerSheetMapper.class);
    private final GsSettlementService service = new GsSettlementService(itemMapper, batchMapper, taskMapper, roundMapper,
        visitorMapper, audit, sheetMapper);
    private MockedStatic<TenantHelper> tenant;

    @org.junit.jupiter.api.BeforeAll
    static void initTableInfo() {
        com.baomidou.mybatisplus.core.MybatisConfiguration cfg = new com.baomidou.mybatisplus.core.MybatisConfiguration();
        org.apache.ibatis.builder.MapperBuilderAssistant a = new org.apache.ibatis.builder.MapperBuilderAssistant(cfg, "");
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(a, GsSettlementItem.class);
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(a, GsSettlementBatch.class);
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(a, GsAnswerSheet.class);
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(a, GsRound.class);
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(a, GsTask.class);
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(a, GsVisitor.class);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void batchFiltersApplyBeforePagination() {
        GsBatchQueryBo query = new GsBatchQueryBo();
        query.setBatchNo(" 20261229 ");
        query.setRoundId(5L);
        Date begin = Date.from(Instant.parse("2026-12-29T00:00:00Z"));
        Date end = Date.from(Instant.parse("2026-12-29T23:59:59Z"));
        query.setBeginTime(begin);
        query.setEndTime(end);
        when(batchMapper.selectPage(any(Page.class), any(Wrapper.class))).thenAnswer(call -> {
            Page<GsSettlementBatch> page = call.getArgument(0);
            page.setTotal(21);
            return page;
        });

        var result = service.batches(query, new PageQuery(10, 2));
        ArgumentCaptor<Wrapper> wrapper = ArgumentCaptor.forClass(Wrapper.class);
        ArgumentCaptor<Page> page = ArgumentCaptor.forClass(Page.class);
        verify(batchMapper).selectPage(page.capture(), wrapper.capture());
        assertEquals(2, page.getValue().getCurrent());
        assertEquals(10, page.getValue().getSize());
        assertEquals(21, result.getTotal());
        Date nextDay = Date.from(Instant.parse("2026-12-30T00:00:00Z"));
        assertTrue(params(wrapper.getValue()).containsAll(List.of("%20261229%", 5L, begin, nextDay)));
        String sql = wrapper.getValue().getSqlSegment();
        assertTrue(sql.contains("batch_no LIKE"));
        assertTrue(sql.contains("round_id ="));
        assertTrue(sql.contains("create_time >="));
        assertTrue(sql.contains("create_time < "));
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void batchFiltersAllowOpenEndedTimeRange() {
        GsBatchQueryBo query = new GsBatchQueryBo();
        query.setBeginTime(new Date(1000));
        when(batchMapper.selectPage(any(Page.class), any(Wrapper.class))).thenAnswer(call -> call.getArgument(0));

        service.batches(query, new PageQuery(10, 1));
        ArgumentCaptor<Wrapper> wrapper = ArgumentCaptor.forClass(Wrapper.class);
        verify(batchMapper).selectPage(any(Page.class), wrapper.capture());
        String sql = wrapper.getValue().getSqlSegment();
        assertTrue(sql.contains("create_time >="));
        assertFalse(sql.contains("create_time <"));
    }

    @BeforeEach
    void setUp() {
        tenant = mockStatic(TenantHelper.class);
        tenant.when(TenantHelper::getTenantId).thenReturn("123456");
    }

    @AfterEach
    void tearDown() {
        tenant.close();
    }

    private static GsCompensationBo bo(String amount, String reason) {
        GsCompensationBo bo = new GsCompensationBo();
        bo.setTaskId(10L);
        bo.setVisitorId(7L);
        bo.setAmount(amount == null ? null : new BigDecimal(amount));
        bo.setReason(reason);
        return bo;
    }

    private GsTask task(Long visitorId) {
        GsTask t = new GsTask();
        t.setTaskId(10L);
        t.setRoundId(5L);
        t.setVisitorId(visitorId);
        when(taskMapper.selectById(10L)).thenReturn(t);
        when(visitorMapper.selectById(7L)).thenReturn(new GsVisitor());
        return t;
    }

    /** 取出查询条件里的参数值，用来核对任务、访问员、kind 都进了条件 */
    private static java.util.Collection<Object> params(Wrapper<?> w) {
        // 条件在取 SQL 片段时才展开，先触发一次
        w.getSqlSegment();
        return ((LambdaQueryWrapper<?>) w).getParamNameValuePairs().values();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private Wrapper<GsSettlementItem> capturedItemQuery() {
        ArgumentCaptor<Wrapper> c = ArgumentCaptor.forClass(Wrapper.class);
        verify(itemMapper).selectList(c.capture());
        return c.getValue();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private Wrapper<GsAnswerSheet> capturedSheetQuery() {
        ArgumentCaptor<Wrapper> c = ArgumentCaptor.forClass(Wrapper.class);
        verify(sheetMapper).selectList(c.capture());
        return c.getValue();
    }

    @Test
    void taskItemQueryUsesOnlyTaskPaymentsForTheSelectedTask() {
        task(8L);
        when(itemMapper.selectList(any())).thenReturn(List.of(itemFor(7L)));
        service.addCompensation(bo("20", "补拍"));
        java.util.Collection<Object> p = params(capturedItemQuery());
        assertTrue(p.contains(10L) && p.contains("task"), p.toString());
        assertEquals(2, p.size());
    }

    @Test
    void answerSheetQueryUsesSheetsOnTheSelectedTaskEvenWithoutCurrentVisitor() {
        // 到店后被撤回、任务取消：没有结算条目，但有答卷
        task(null);
        when(sheetMapper.selectList(any())).thenReturn(List.of(sheetFor(7L)));
        service.addCompensation(bo("20", "到店后任务取消"));
        java.util.Collection<Object> p = params(capturedSheetQuery());
        assertEquals(List.of(10L), List.copyOf(p));
        verify(itemMapper).insert(any(GsSettlementItem.class));
    }

    @Test
    void compensationPersonOptionsUseDeduplicatedUndertakersOfTheRequestedTask() {
        task(7L);
        when(itemMapper.selectList(any())).thenReturn(List.of(itemFor(7L), itemFor(8L)));
        when(sheetMapper.selectList(any())).thenReturn(List.of(sheetFor(7L), sheetFor(9L)));
        when(visitorMapper.selectPage(any(Page.class), any(Wrapper.class))).thenAnswer(call -> {
            Wrapper<?> query = call.getArgument(1);
            assertTrue(params(query).containsAll(List.of(7L, 8L, 9L, "%小王%")));
            assertTrue(query.getSqlSelect().contains("real_name"));
            assertFalse(query.getSqlSelect().contains("mobile"));
            return call.getArgument(0);
        });
        service.compensationVisitorOptions(10L, "小王", new PageQuery(30, 1));
        verify(visitorMapper).selectPage(any(Page.class), any(Wrapper.class));
    }

    @Test
    void rejectsVisitorWhoNeverUndertookTheTask() {
        task(8L);
        ServiceException e = assertThrows(ServiceException.class, () -> service.addCompensation(bo("20", "补拍")));
        assertEquals("该访问员没有承接过这个任务，不能补偿", e.getMessage());
        verify(itemMapper, never()).insert(any(GsSettlementItem.class));
    }

    @Test
    void acceptsCurrentUndertaker() {
        task(7L);
        service.addCompensation(bo("20", "补拍"));
        ArgumentCaptor<GsSettlementItem> c = ArgumentCaptor.forClass(GsSettlementItem.class);
        verify(itemMapper).insert(c.capture());
        assertEquals("compensation", c.getValue().getKind());
        assertEquals("pending", c.getValue().getStatus());
        assertEquals(new BigDecimal("20.00"), c.getValue().getAmount());
        assertEquals(5L, c.getValue().getRoundId());
        verify(audit).record(anyString(), any(), anyString(), isNull(), any(), anyString());
    }

    @Test
    void acceptsVisitorWithReleasedTaskItemAfterWithdraw() {
        // 任务已被撤回给别人，但这位访问员有放行的任务结算条目
        task(8L);
        when(itemMapper.selectList(any())).thenReturn(List.of(itemFor(7L)));
        service.addCompensation(bo("20", "补拍"));
        verify(itemMapper).insert(any(GsSettlementItem.class));
    }

    @Test
    void rejectsMissingTaskAndBadFields() {
        assertEquals("任务不存在", assertThrows(ServiceException.class, () -> service.addCompensation(bo("20", "x"))).getMessage());
        assertEquals("补偿原因不能为空", assertThrows(ServiceException.class, () -> service.addCompensation(bo("20", " "))).getMessage());
        assertEquals("补偿金额必须大于 0", assertThrows(ServiceException.class, () -> service.addCompensation(bo("0", "x"))).getMessage());
        verify(itemMapper, never()).insert(any(GsSettlementItem.class));
    }

    @Test
    void missingOrCrossBrandTaskCannotProvideCompensationVisitors() {
        assertThrows(ServiceException.class, () -> service.compensationVisitorOptions(42L, "", new PageQuery(30, 1)));
        verifyNoInteractions(itemMapper, sheetMapper, visitorMapper);
    }

    @Test
    void taskSearchPagesAndIncludesEvidenceForPreviouslyAssignedCancelledTasks() {
        when(taskMapper.selectPage(any(Page.class), any(Wrapper.class))).thenAnswer(call -> {
            Page<GsTask> page = call.getArgument(0);
            Wrapper<?> query = call.getArgument(1);
            assertEquals(7, page.getCurrent());
            assertEquals(30, page.getSize());
            assertTrue(params(query).containsAll(List.of(5L, "%S201%")));
            assertTrue(query.getSqlSegment().contains("gs_answer_sheet"));
            assertTrue(query.getSqlSegment().contains("i.kind = 'task'"));
            assertTrue(query.getSqlSegment().contains("gs_task.tenant_id"));
            GsTask cancelled = new GsTask();
            cancelled.setTaskId(201L);
            cancelled.setStoreCode("S201");
            cancelled.setStoreName("原到店");
            return page.setRecords(List.of(cancelled)).setTotal(201);
        });
        var options = service.compensationTaskOptions(5L, "S201", new PageQuery(30, 7));
        assertEquals(201, options.getTotal());
        assertEquals("S201", options.getRows().getFirst().storeCode());
    }

    @Test
    void itemPeopleSearchCannotReadVisitorsWithoutEntriesInTheActiveBrandAndRound() {
        when(visitorMapper.selectPage(any(Page.class), any(Wrapper.class))).thenAnswer(call -> {
            Wrapper<?> query = call.getArgument(1);
            assertTrue(query.getSqlSegment().contains("i.tenant_id"));
            assertTrue(query.getSqlSegment().contains("i.round_id"));
            assertTrue(params(query).containsAll(List.of("123456", 5L, "%小王%")));
            return call.getArgument(0);
        });
        service.itemVisitorOptions(5L, "小王", new PageQuery(30, 1));
        verify(visitorMapper).selectPage(any(Page.class), any(Wrapper.class));
    }

    private static GsSettlementItem itemFor(long visitorId) {
        GsSettlementItem item = new GsSettlementItem();
        item.setVisitorId(visitorId);
        return item;
    }

    private static GsAnswerSheet sheetFor(long visitorId) {
        GsAnswerSheet sheet = new GsAnswerSheet();
        sheet.setVisitorId(visitorId);
        return sheet;
    }

    @Test
    void removeOnlyPendingCompensation() {
        GsSettlementItem taskItem = new GsSettlementItem();
        taskItem.setKind("task");
        taskItem.setStatus("pending");
        when(itemMapper.selectById(1L)).thenReturn(taskItem);
        assertEquals("只能删除补偿条目", assertThrows(ServiceException.class, () -> service.removeCompensation(1L)).getMessage());
        GsSettlementItem exported = new GsSettlementItem();
        exported.setKind("compensation");
        exported.setStatus("exported");
        when(itemMapper.selectById(2L)).thenReturn(exported);
        assertEquals("已出表的补偿不能删除", assertThrows(ServiceException.class, () -> service.removeCompensation(2L)).getMessage());
        verify(itemMapper, never()).delete(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));
    }

    @Test
    void generateWithNothingPendingFailsAndWritesNoAudit() {
        when(batchMapper.lastBatchNo(anyString(), anyString())).thenReturn(null);
        when(itemMapper.markExported(anyString(), any(), anyLong(), any())).thenReturn(0);
        ServiceException e = assertThrows(ServiceException.class, () -> service.generate(new GsBatchBo()));
        assertEquals("没有待结算的条目", e.getMessage());
        verify(audit, never()).record(anyString(), any(), anyString(), any(), any(), any());
    }
}
