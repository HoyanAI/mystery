package org.dromara.gs.settlement.service;

import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.tenant.helper.TenantHelper;
import org.dromara.gs.answer.domain.GsAnswerSheet;
import org.dromara.gs.answer.mapper.GsAnswerSheetMapper;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.review.domain.GsSettlementItem;
import org.dromara.gs.review.mapper.GsSettlementItemMapper;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.settlement.domain.bo.GsBatchBo;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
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
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(a, GsAnswerSheet.class);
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
        verify(itemMapper).selectCount(c.capture());
        return c.getValue();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private Wrapper<GsAnswerSheet> capturedSheetQuery() {
        ArgumentCaptor<Wrapper> c = ArgumentCaptor.forClass(Wrapper.class);
        verify(sheetMapper).selectCount(c.capture());
        return c.getValue();
    }

    @Test
    void taskItemQueryFiltersTaskVisitorAndKind() {
        task(8L);
        when(itemMapper.selectCount(any())).thenReturn(1L);
        service.addCompensation(bo("20", "补拍"));
        java.util.Collection<Object> p = params(capturedItemQuery());
        assertTrue(p.contains(10L) && p.contains(7L) && p.contains("task"), p.toString());
        // 已有任务结算条目就不再查答卷
        verify(sheetMapper, never()).selectCount(any());
    }

    @Test
    void answerSheetQueryFiltersTaskAndVisitor() {
        // 到店后被撤回、任务取消：没有结算条目，但有答卷
        task(8L);
        when(itemMapper.selectCount(any())).thenReturn(0L);
        when(sheetMapper.selectCount(any())).thenReturn(1L);
        service.addCompensation(bo("20", "到店后任务取消"));
        java.util.Collection<Object> p = params(capturedSheetQuery());
        assertTrue(p.contains(10L) && p.contains(7L), p.toString());
        assertEquals(2, p.size());
        verify(itemMapper).insert(any(GsSettlementItem.class));
    }

    @Test
    void currentUndertakerNeedsNoQueryResult() {
        task(7L);
        when(itemMapper.selectCount(any())).thenReturn(0L);
        service.addCompensation(bo("20", "补拍"));
        verify(sheetMapper, never()).selectCount(any());
    }

    @Test
    void rejectsVisitorWhoNeverUndertookTheTask() {
        task(8L);
        when(itemMapper.selectCount(any())).thenReturn(0L);
        when(sheetMapper.selectCount(any())).thenReturn(0L);
        ServiceException e = assertThrows(ServiceException.class, () -> service.addCompensation(bo("20", "补拍")));
        assertEquals("该访问员没有承接过这个任务，不能补偿", e.getMessage());
        verify(itemMapper, never()).insert(any(GsSettlementItem.class));
    }

    @Test
    void acceptsCurrentUndertaker() {
        task(7L);
        when(itemMapper.selectCount(any())).thenReturn(0L);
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
        when(itemMapper.selectCount(any())).thenReturn(1L);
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
