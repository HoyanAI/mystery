package org.dromara.gs.dictation.service;

import com.baomidou.mybatisplus.core.conditions.AbstractWrapper;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.answer.service.GsAppTaskAccess;
import org.dromara.gs.attachment.store.GsObjectStore;
import org.dromara.gs.dictation.domain.GsDictation;
import org.dromara.gs.dictation.mapper.GsDictationMapper;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchemaParser;
import org.dromara.gs.review.service.GsReviewData;
import org.dromara.gs.task.domain.GsTask;
import org.dromara.gs.task.mapper.GsTaskMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.core.task.TaskExecutor;
import org.springframework.mock.web.MockMultipartFile;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 口述服务：off 模式拒绝、异步结果带 transcribing 条件写回、失败与重试计次
 */
@Tag("dev")
@Tag("prod")
class GsDictationServiceTest {

    private static final String SCHEMA = """
        [{"type":"gsModule","field":"m_1","title":"模块","children":[
          {"type":"input","field":"q_a","title":"总体评价","gs":{"kind":"textarea","transcribe":true}}
        ]}]
        """;

    @BeforeAll
    static void initTableInfo() {
        com.baomidou.mybatisplus.core.MybatisConfiguration cfg = new com.baomidou.mybatisplus.core.MybatisConfiguration();
        org.apache.ibatis.builder.MapperBuilderAssistant a = new org.apache.ibatis.builder.MapperBuilderAssistant(cfg, "");
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(a, GsDictation.class);
    }

    private final GsDictationMapper mapper = mock(GsDictationMapper.class);
    private final GsTaskMapper taskMapper = mock(GsTaskMapper.class);
    private final GsAppTaskAccess access = mock(GsAppTaskAccess.class);
    private final GsObjectStore store = mock(GsObjectStore.class);
    private final GsReviewData reviewData = mock(GsReviewData.class);
    private final GsMockSpeechService speech = new GsMockSpeechService();
    private final AtomicInteger executed = new AtomicInteger();
    private final TaskExecutor executor = r -> executed.incrementAndGet();

    @BeforeEach
    void setUp() {
        GsTask task = new GsTask();
        task.setTaskId(100L);
        task.setVersionId(7L);
        when(taskMapper.selectById(100L)).thenReturn(task);
        when(reviewData.version(7L)).thenReturn(new GsReviewData.VersionInfo(7L,
            QuestionnaireSchemaParser.parse(QuestionnaireJson.read(SCHEMA)), "pass_rate"));
    }

    private GsDictationService service(String mode, GsSpeechService s) {
        return new GsDictationService(mapper, taskMapper, access, store, s, reviewData, executor, mode);
    }

    private static GsDictation row(int attempts, String status) {
        GsDictation d = new GsDictation();
        d.setDictationId(5L);
        d.setTaskId(100L);
        d.setQuestionKey("q_a");
        d.setStatus(status);
        d.setAttempts(attempts);
        d.setDurationSec(12);
        d.setStore("local");
        d.setObjectKey("gs/100001/100/dictation/5.webm");
        d.setContentType("audio/webm");
        return d;
    }

    private Map<String, Object> lastUpdateParams() {
        ArgumentCaptor<Wrapper<GsDictation>> w = ArgumentCaptor.forClass(Wrapper.class);
        verify(mapper).update(isNull(), w.capture());
        w.getValue().getSqlSegment();
        return ((AbstractWrapper<?, ?, ?>) w.getValue()).getParamNameValuePairs();
    }

    @Test
    void offModeRejectsUploadAndOrganizeWithoutTouchingStorage() {
        GsDictationService svc = service("off", speech);
        MockMultipartFile f = new MockMultipartFile("file", "a.webm", "audio/webm", new byte[]{0x1A, 0x45, (byte) 0xDF, (byte) 0xA3});
        ServiceException e = assertThrows(ServiceException.class, () -> svc.upload(1L, "q_a", 10, f));
        assertEquals("口述转写服务未开通，请手工填写", e.getMessage());
        assertThrows(ServiceException.class, () -> svc.organize(5L, null));
        verify(store, never()).put(anyString(), any(), anyLong(), anyString());
        verify(mapper, never()).insert(any(GsDictation.class));
    }

    @Test
    void successWritesDoneWithTranscribingCondition() {
        assertEquals(1, service("mock", speech).processRow(row(0, "transcribing")));
        Map<String, Object> p = lastUpdateParams();
        assertEquals(1, p.values().stream().filter("transcribing"::equals).count(), "只有条件里带 status = 'transcribing'：" + p);
        assertTrue(p.containsValue("done"), p.toString());
        assertTrue(p.containsValue("（模拟转写）时长约 12 秒的口述内容"), p.toString());
        assertTrue(p.containsValue("【整理】（模拟转写）时长约 12 秒的口述内容"), p.toString());
        assertTrue(p.containsValue(1), "attempts 记为 1");
    }

    @Test
    void failingSpeechWritesFailedWithError() {
        speech.setFailing(true);
        service("mock", speech).processRow(row(0, "transcribing"));
        Map<String, Object> p = lastUpdateParams();
        assertTrue(p.containsValue("failed"), p.toString());
        assertTrue(p.containsValue("模拟转写失败"), p.toString());
        assertFalse(p.containsValue("done"));
    }

    @Test
    void exceptionKeepsTranscribingAndCountsAttempt() {
        GsSpeechService throwing = new GsSpeechService() {
            @Override
            public Result transcribe(Audio audio) {
                throw new IllegalStateException("超时");
            }

            @Override
            public Result organize(String transcript, String questionTitle) {
                throw new AssertionError("不应到这里");
            }
        };
        service("mock", throwing).processRow(row(0, "transcribing"));
        Map<String, Object> p = lastUpdateParams();
        // 条件与 set 里各一个 transcribing
        assertEquals(2, p.values().stream().filter("transcribing"::equals).count());
        assertTrue(p.containsValue(1));
    }

    @Test
    void thirdExceptionMarksFailed() {
        GsSpeechService throwing = new GsSpeechService() {
            @Override
            public Result transcribe(Audio audio) {
                throw new IllegalStateException("超时");
            }

            @Override
            public Result organize(String transcript, String questionTitle) {
                return Result.ok("x");
            }
        };
        service("mock", throwing).processRow(row(GsDictationJudge.MAX_ATTEMPTS - 1, "transcribing"));
        Map<String, Object> p = lastUpdateParams();
        assertTrue(p.containsValue("failed"), p.toString());
        assertTrue(p.containsValue(GsDictationJudge.MAX_ATTEMPTS));
    }

    @Test
    void offModeMarksPendingRecordsFailedWithoutCallingService() {
        GsSpeechService never = new GsSpeechService() {
            @Override
            public Result transcribe(Audio audio) {
                throw new AssertionError("不应调用");
            }

            @Override
            public Result organize(String transcript, String questionTitle) {
                throw new AssertionError("不应调用");
            }
        };
        service("off", never).processRow(row(0, "transcribing"));
        assertTrue(lastUpdateParams().containsValue("口述转写服务未开通，请手工填写"));
    }

    @Test
    void alreadyHandledRecordIsSkipped() {
        when(mapper.selectById(5L)).thenReturn(row(1, "done"));
        assertEquals(0, service("mock", speech).process(5L));
        verify(mapper, times(0)).update(isNull(), any(Wrapper.class));
    }
}
