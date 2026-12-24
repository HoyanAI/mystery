package org.dromara.gs.answer.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;

import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.answer.domain.vo.GsAppTaskVo;
import org.dromara.gs.answer.mapper.GsAnswerSheetMapper;
import org.dromara.gs.common.VisitorScope;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.task.GsTaskStatus;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.dromara.system.mapper.SysTenantMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** 访问员端放行后只能看摘要，直接请求内容也要被拦截。 */
@Tag("dev")
@Tag("prod")
class GsReleasedTaskAccessTest {

    @BeforeAll
    static void initTableInfo() {
        for (Class<?> type : List.of(GsTask.class, GsRound.class)) {
            TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), type);
        }
    }

    private final GsAppTaskAccess access = mock(GsAppTaskAccess.class);
    private final GsTaskMapper tasks = mock(GsTaskMapper.class);
    private final GsAnswerSheetMapper sheets = mock(GsAnswerSheetMapper.class);
    private final SysTenantMapper tenants = mock(SysTenantMapper.class);
    private final GsAppAnswerService service = new GsAppAnswerService(tasks, null, tenants, sheets, null,
        null, null, access, null, null, null, null);
    private final GsTask task = new GsTask();

    @BeforeEach
    void setup() {
        task.setTaskId(11L);
        task.setRoundId(22L);
        task.setTenantId("100001");
        task.setStatus(GsTaskStatus.RELEASED);
        task.setStoreName("示例门店");
        task.setCity("上海");
        task.setStoreCode("001");
        task.setAddress("详细地址");
        task.setFinalPrice(BigDecimal.TEN);
        when(access.requireOwnedTask(11L)).thenReturn(task);
    }

    @Test
    void listAndDetailExposeOnlySummaryAndNavigationKeys() {
        GsRound round = new GsRound();
        round.setRoundId(22L);
        round.setRoundName("内部轮次");
        round.setStartDate(LocalDate.of(2026, 12, 1));
        round.setEndDate(LocalDate.of(2026, 12, 31));
        try (var scope = mockStatic(VisitorScope.class)) {
            scope.when(() -> VisitorScope.listOwned(eq(tasks), any(), any())).thenReturn(List.of(task));
            scope.when(() -> VisitorScope.crossTenant(any())).thenReturn(List.of(round));
            GsAppTaskVo detail = service.taskDetail(11L);
            assertEquals(List.of(detail), service.listTasks("submitted"));
            Set<String> fields = new HashSet<>();
            QuestionnaireJson.read(QuestionnaireJson.write(detail)).propertyNames().forEach(fields::add);
            assertEquals(Set.of("taskId", "storeName", "startDate", "endDate", "status", "visitorStatus", "finalPrice"), fields);
            assertEquals("示例门店", detail.getStoreName());
            assertEquals(round.getStartDate(), detail.getStartDate());
            assertEquals(round.getEndDate(), detail.getEndDate());
            assertEquals("submitted", detail.getVisitorStatus());
            assertEquals("released", detail.getStatus());
            assertEquals(BigDecimal.TEN, detail.getFinalPrice());
            scope.verify(() -> VisitorScope.listOwned(eq(sheets), any(), any()), never());
        }
        verifyNoInteractions(tenants, sheets);
    }

    @Test
    void releasedTaskCannotReadQuestionnaireOrSheet() {
        assertEquals(403, assertThrows(ServiceException.class, () -> service.questionnaire(11L)).getCode());
        assertEquals(403, assertThrows(ServiceException.class, () -> service.sheet(11L)).getCode());
        verify(access, never()).read(any(), any());
    }

    @Test
    void onlyActiveFillingAndCorrectionPermitQuestionAccess() {
        for (String status : List.of("ready", "doing", "returned")) {
            task.setStatus(status);
            assertDoesNotThrow(() -> GsAppTaskAccess.requireContentReadable(task));
        }
        for (String status : List.of("scoring", "rescoring", "qc", "released")) {
            task.setStatus(status);
            assertEquals(403, assertThrows(ServiceException.class, () -> GsAppTaskAccess.requireContentReadable(task)).getCode());
            assertThrows(ServiceException.class, () -> GsAppTaskAccess.requireWritableStatus(task));
        }
    }
}
