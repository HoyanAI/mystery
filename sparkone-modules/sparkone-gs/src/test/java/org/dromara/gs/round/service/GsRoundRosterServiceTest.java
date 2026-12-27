package org.dromara.gs.round.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.common.GsTenantGuard;
import org.dromara.gs.round.GsRoundStatus;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.domain.GsRoundStore;
import org.dromara.gs.round.domain.bo.GsRoundStoreItemBo;
import org.dromara.gs.round.domain.bo.GsRoundStoresBo;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.round.mapper.GsRoundStoreMapper;
import org.dromara.gs.round.service.impl.GsRoundServiceImpl;
import org.dromara.gs.store.domain.GsStore;
import org.dromara.gs.store.domain.bo.GsStoreBo;
import org.dromara.gs.store.domain.vo.GsStoreVo;
import org.dromara.gs.store.mapper.GsStoreMapper;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@Tag("dev")
class GsRoundRosterServiceTest {

    private final GsRoundMapper rounds = mock(GsRoundMapper.class);
    private final GsRoundStoreMapper roster = mock(GsRoundStoreMapper.class);
    private final GsStoreMapper stores = mock(GsStoreMapper.class);
    private final GsTaskMapper tasks = mock(GsTaskMapper.class);
    private final GsAuditLogService audit = mock(GsAuditLogService.class);
    private final GsRoundServiceImpl service = new GsRoundServiceImpl(rounds, roster, tasks, stores, null, null, null, null, audit, null, null);

    @BeforeAll
    static void initTableInfo() {
        var assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, GsRound.class);
        TableInfoHelper.initTableInfo(assistant, GsStore.class);
        TableInfoHelper.initTableInfo(assistant, GsRoundStore.class);
    }

    @Test
    void draftPriceChangesExistingRelationAndLeavesTasksUntouched() {
        round(GsRoundStatus.DRAFT);
        when(rounds.update(isNull(), any())).thenReturn(1);
        GsRoundStore row = new GsRoundStore();
        row.setId(41L);
        row.setRoundId(7L);
        row.setStoreId(11L);
        row.setBasePrice(new BigDecimal("200.00"));
        when(roster.selectList(any())).thenAnswer(call -> {
            LambdaQueryWrapper<GsRoundStore> query = call.getArgument(0);
            assertTrue(query.getSqlSegment().contains("round_id ="));
            assertTrue(query.getParamNameValuePairs().containsValue(7L));
            assertTrue(query.getParamNameValuePairs().containsValue(11L));
            return List.of(row);
        });

        try (var guard = mockStatic(GsTenantGuard.class)) {
            service.updateStorePrices(7L, prices(11L));
        }
        assertEquals(new BigDecimal("180.00"), row.getBasePrice());
        assertEquals(41L, row.getId());
        verify(roster).updateBatchById(List.of(row), 500);
        verifyNoInteractions(tasks, stores);
    }

    @Test
    void mismatchedOrRepeatedStoresAndPublishedRoundsCannotChangePrices() {
        round(GsRoundStatus.DRAFT);
        when(rounds.update(isNull(), any())).thenReturn(1);
        when(roster.selectList(any())).thenReturn(List.of());
        try (var guard = mockStatic(GsTenantGuard.class)) {
            assertThrows(ServiceException.class, () -> service.updateStorePrices(7L, prices(11L)));
            assertThrows(ServiceException.class, () -> service.updateStorePrices(7L, prices(11L, 11L)));
            round(GsRoundStatus.RUNNING);
            assertThrows(ServiceException.class, () -> service.updateStorePrices(7L, prices(11L)));
            GsRoundStoresBo staleAdd = prices(11L);
            staleAdd.setExpectedRoundStatus(GsRoundStatus.DRAFT);
            assertThrows(ServiceException.class, () -> service.addStores(7L, staleAdd));
        }
        verify(roster, never()).updateBatchById(any(), anyInt());
        verifyNoInteractions(tasks, stores, audit);
    }

    @Test
    void candidatesFilterBeforePaginationAndRejectOversizedFullSelection() {
        round(GsRoundStatus.DRAFT);
        GsStoreBo filters = new GsStoreBo();
        filters.setCity("杭州");
        when(stores.<Page<GsStoreVo>>selectVoPage(any(), any())).thenAnswer(call -> {
            LambdaQueryWrapper<GsStore> query = call.getArgument(1);
            assertTrue(query.getSqlSegment().contains("NOT IN (SELECT store_id FROM gs_round_store"));
            assertTrue(query.getParamNameValuePairs().values().containsAll(List.of("0", "杭州", 7L)));
            Page<GsStore> page = call.getArgument(0);
            if (page.getSize() == GsRoundStoresBo.MAX_ITEMS + 1L) {
                return new Page<GsStoreVo>().setRecords(Collections.nCopies((int) page.getSize(), new GsStoreVo()));
            }
            assertEquals(2, page.getCurrent());
            assertEquals(10, page.getSize());
            return new Page<GsStoreVo>().setTotal(20).setRecords(List.of(new GsStoreVo()));
        });
        try (var guard = mockStatic(GsTenantGuard.class)) {
            assertEquals(20, service.listStoreCandidates(7L, filters, new PageQuery(10, 2), false).getTotal());
            assertThrows(ServiceException.class, () -> service.listStoreCandidates(7L, filters, new PageQuery(10, 1), true));
        }
    }

    private void round(String status) {
        GsRound row = new GsRound();
        row.setRoundId(7L);
        row.setStatus(status);
        when(rounds.selectById(7L)).thenReturn(row);
    }

    private GsRoundStoresBo prices(Long... storeIds) {
        GsRoundStoresBo bo = new GsRoundStoresBo();
        bo.setItems(List.of(storeIds).stream().map(id -> {
            GsRoundStoreItemBo item = new GsRoundStoreItemBo();
            item.setStoreId(id);
            item.setBasePrice(new BigDecimal("180"));
            return item;
        }).toList());
        return bo;
    }
}
