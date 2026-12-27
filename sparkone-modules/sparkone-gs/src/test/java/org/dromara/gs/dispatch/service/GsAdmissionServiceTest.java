package org.dromara.gs.dispatch.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.audit.service.GsAuditLogService;
import org.dromara.gs.invitation.domain.GsAdmission;
import org.dromara.gs.invitation.mapper.GsAdmissionMapper;
import org.dromara.gs.round.GsRoundStatus;
import org.dromara.gs.round.domain.GsRound;
import org.dromara.gs.round.mapper.GsRoundMapper;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.dromara.gs.task.service.GsTaskOpenService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 准入通过的公共写入：来源、幂等、推进任务
 */
@Tag("dev")
@Tag("prod")
class GsAdmissionServiceTest {

    private final GsAdmissionMapper admissions = mock(GsAdmissionMapper.class);
    private final GsRoundMapper rounds = mock(GsRoundMapper.class);
    private final GsTaskMapper tasks = mock(GsTaskMapper.class);
    private final GsTaskOpenService open = mock(GsTaskOpenService.class);
    private final GsAdmissionService service = new GsAdmissionService(admissions, rounds, tasks, open, mock(GsAuditLogService.class));
    private final GsRound round = new GsRound();
    private final GsTask task = new GsTask();

    @BeforeAll
    static void initTableInfo() {
        for (Class<?> c : List.of(GsAdmission.class, GsTask.class)) {
            TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), c);
        }
    }

    @BeforeEach
    void setUp() {
        round.setStatus(GsRoundStatus.RUNNING);
        when(rounds.selectById(30L)).thenReturn(round);
        when(tasks.selectList(any())).thenReturn(List.of(task));
    }

    @Test
    void examPassLocksThenWritesSourceAndOpensGatedTask() {
        service.pass(30L, 40L, GsAdmissionService.SOURCE_EXAM, null);
        ArgumentCaptor<GsAdmission> saved = ArgumentCaptor.forClass(GsAdmission.class);
        var order = inOrder(admissions, open);
        order.verify(admissions).lockKey("30:40");
        order.verify(admissions).insert(saved.capture());
        order.verify(open).tryOpen(task);
        assertEquals("exam", saved.getValue().getSource());
        assertNull(saved.getValue().getOperator());
        assertTrue(saved.getValue().getPassed());
    }

    @Test
    void alreadyPassedKeepsOriginalRecordButStillOpensTask() {
        GsAdmission exist = new GsAdmission();
        exist.setPassed(true);
        when(admissions.selectOne(any(), anyBoolean())).thenReturn(exist);
        service.pass(30L, 40L, GsAdmissionService.SOURCE_EXAM, null);
        verify(admissions, never()).insert(any(GsAdmission.class));
        verify(admissions, never()).update(any(), any());
        verify(open).tryOpen(task);
    }

    @Test
    void finishedRoundIsRejected() {
        round.setStatus(GsRoundStatus.FINISHED);
        assertThrows(ServiceException.class, () -> service.pass(30L, 40L, GsAdmissionService.SOURCE_MANUAL, 1L));
        verify(admissions, never()).insert(any(GsAdmission.class));
    }
}
