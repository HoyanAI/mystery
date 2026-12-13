package org.dromara.gs.store.listener;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.store.domain.GsStore;
import org.dromara.gs.store.domain.vo.GsStoreImportVo;
import org.dromara.gs.store.mapper.GsStoreMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 门店导入的逐行校验，不连库
 */
@Tag("dev")
@Tag("prod")
class GsStoreImportListenerTest {

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), GsStore.class);
    }

    private static GsStoreImportVo row(String code, String name, String city) {
        GsStoreImportVo vo = new GsStoreImportVo();
        vo.setStoreCode(code);
        vo.setStoreName(name);
        vo.setCity(city);
        return vo;
    }

    private static String analysis(GsStoreImportListener listener) {
        listener.doAfterAllAnalysed(null);
        return listener.getExcelResult().getAnalysis();
    }

    @Test
    void importsNewRowsAndFillsDefaults() {
        GsStoreMapper mapper = mock(GsStoreMapper.class);
        GsStoreImportListener listener = new GsStoreImportListener(mapper, false);
        listener.invoke(row(" A001 ", "一号店", "上海"), null);
        listener.doAfterAllAnalysed(null);
        ArgumentCaptor<GsStore> captor = ArgumentCaptor.forClass(GsStore.class);
        verify(mapper).insert(captor.capture());
        assertEquals("A001", captor.getValue().getStoreCode());
        assertEquals("0", captor.getValue().getStatus());
        assertTrue(listener.getExcelResult().getAnalysis().contains("成功 1 条，失败 0 条"));
    }

    @Test
    void rejectsMissingRequiredFieldsWithReasons() {
        GsStoreMapper mapper = mock(GsStoreMapper.class);
        GsStoreImportListener listener = new GsStoreImportListener(mapper, false);
        listener.invoke(row("A001", "一号店", "上海"), null);
        listener.invoke(row("", "二号店", "上海"), null);
        listener.invoke(row("A003", " ", "上海"), null);
        listener.invoke(row("A004", "四号店", null), null);
        String msg = analysis(listener);
        assertTrue(msg.contains("成功 1 条，失败 3 条"), msg);
        assertTrue(msg.contains("门店编码不能为空") && msg.contains("门店名称不能为空") && msg.contains("城市不能为空"), msg);
        verify(mapper, times(1)).insert(any(GsStore.class));
    }

    @Test
    void rejectsDuplicateCodeInsideFile() {
        GsStoreMapper mapper = mock(GsStoreMapper.class);
        GsStoreImportListener listener = new GsStoreImportListener(mapper, true);
        listener.invoke(row("A001", "一号店", "上海"), null);
        listener.invoke(row("A001", "重复店", "上海"), null);
        String msg = analysis(listener);
        assertTrue(msg.contains("门店编码在文件内重复"), msg);
        assertTrue(msg.contains("成功 1 条，失败 1 条"), msg);
    }

    @Test
    void existingCodeIsErrorWithoutUpdateSupport() {
        GsStoreMapper mapper = mock(GsStoreMapper.class);
        GsStore exist = new GsStore();
        exist.setStoreId(7L);
        when(mapper.selectOne(any(Wrapper.class), anyBoolean())).thenReturn(exist);
        GsStoreImportListener listener = new GsStoreImportListener(mapper, false);
        listener.invoke(row("A001", "一号店", "上海"), null);
        ServiceException e = assertThrows(ServiceException.class, () -> analysis(listener));
        assertTrue(e.getMessage().contains("门店编码已存在"), e.getMessage());
        verify(mapper, never()).insert(any(GsStore.class));
        verify(mapper, never()).update(any(), any(Wrapper.class));
    }

    @Test
    void existingCodeIsUpdatedWithUpdateSupport() {
        GsStoreMapper mapper = mock(GsStoreMapper.class);
        GsStore exist = new GsStore();
        exist.setStoreId(7L);
        when(mapper.selectOne(any(Wrapper.class), anyBoolean())).thenReturn(exist);
        GsStoreImportListener listener = new GsStoreImportListener(mapper, true);
        listener.invoke(row("A001", "新名称", "北京"), null);
        listener.doAfterAllAnalysed(null);
        verify(mapper).update(any(), any(Wrapper.class));
        verify(mapper, never()).insert(any(GsStore.class));
        assertTrue(analysis(listener).contains("更新成功"));
    }

    @Test
    void emptyFileIsRejected() {
        GsStoreImportListener listener = new GsStoreImportListener(mock(GsStoreMapper.class), false);
        assertThrows(ServiceException.class, () -> analysis(listener));
    }

    @Test
    void overlongFieldIsRejected() {
        GsStoreMapper mapper = mock(GsStoreMapper.class);
        GsStoreImportListener listener = new GsStoreImportListener(mapper, false);
        listener.invoke(row("A001", "x".repeat(101), "上海"), null);
        ServiceException e = assertThrows(ServiceException.class, () -> analysis(listener));
        assertTrue(e.getMessage().contains("门店名称长度不能超过100"), e.getMessage());
    }

    @Test
    void importsNothingWhenRowLimitExceeded() {
        GsStoreMapper mapper = mock(GsStoreMapper.class);
        GsStoreImportListener listener = new GsStoreImportListener(mapper, false);
        for (int i = 0; i < GsStoreImportListener.MAX_ROWS; i++) {
            listener.invoke(row("C" + i, "店", "上海"), null);
        }
        ServiceException e = assertThrows(ServiceException.class, () -> listener.invoke(row("X", "店", "上海"), null));
        assertTrue(e.getMessage().contains("5000"), e.getMessage());
        verify(mapper, never()).insert(any(GsStore.class));
    }

    @Test
    void translatesUnexpectedAndDuplicateKeyErrors() {
        GsStoreMapper mapper = mock(GsStoreMapper.class);
        when(mapper.insert(any(GsStore.class)))
            .thenThrow(new org.springframework.dao.DuplicateKeyException("uk_gs_store_code detail"))
            .thenThrow(new IllegalStateException("jdbc secret detail"))
            .thenReturn(1);
        GsStoreImportListener listener = new GsStoreImportListener(mapper, false);
        listener.invoke(row("A001", "一号店", "上海"), null);
        listener.invoke(row("A002", "二号店", "上海"), null);
        listener.invoke(row("A003", "三号店", "上海"), null);
        String msg = analysis(listener);
        assertTrue(msg.contains("门店编码已存在"), msg);
        assertTrue(msg.contains("系统异常，请重试"), msg);
        assertTrue(!msg.contains("secret") && !msg.contains("uk_gs_store_code") && !msg.contains("<br/>"), msg);
        assertTrue(msg.contains("成功 1 条，失败 2 条"), msg);
    }
}
