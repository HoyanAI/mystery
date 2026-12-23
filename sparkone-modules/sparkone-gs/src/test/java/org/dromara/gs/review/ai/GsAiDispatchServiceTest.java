package org.dromara.gs.review.ai;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.AbstractWrapper;
import org.dromara.gs.answer.GsAnswerLayer;
import org.dromara.gs.answer.domain.GsAnswerItem;
import org.dromara.gs.answer.domain.GsAnswerSheet;
import org.dromara.gs.answer.mapper.GsAnswerItemMapper;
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

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * AI 分发（off 与 mock 模式、跳过的题不分发）、结果带 pending 条件写回、失败与重试
 */
@Tag("dev")
@Tag("prod")
class GsAiDispatchServiceTest {

    /** q_a 单选（o2 跳到 q_d 跳过 q_b、q_c）；q_b、q_c、q_d、q_img 都是 AI 计分题 */
    private static final String SCHEMA = """
        [{"type":"gsModule","field":"m_1","title":"模块","children":[
          {"type":"radio","field":"q_a","title":"A","options":[{"label":"是","value":"o1","score":0},{"label":"否","value":"o2","score":0}],
           "gs":{"kind":"single","jumps":{"o2":"q_d"}}},
          {"type":"input","field":"q_b","title":"B","gs":{"kind":"text","score":10,"required":true,"scoreSource":"ai"}},
          {"type":"input","field":"q_c","title":"C","gs":{"kind":"text","score":10,"required":true,"scoreSource":"ai"}},
          {"type":"input","field":"q_d","title":"D","gs":{"kind":"text","score":5,"required":true,"scoreSource":"ai"}},
          {"type":"input","field":"q_hid","title":"隐藏","gs":{"kind":"text","score":5,"required":true,"scoreSource":"ai","hiddenFromVisitor":true}},
          {"type":"gsAttachment","field":"q_img","title":"图","gs":{"kind":"image","score":5,"required":true,"scoreSource":"ai"}}
        ]}]
        """;

    @BeforeAll
    static void initTableInfo() {
        com.baomidou.mybatisplus.core.MybatisConfiguration cfg = new com.baomidou.mybatisplus.core.MybatisConfiguration();
        org.apache.ibatis.builder.MapperBuilderAssistant a = new org.apache.ibatis.builder.MapperBuilderAssistant(cfg, "");
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(a, GsAnswerItem.class);
    }

    private final GsAnswerItemMapper itemMapper = mock(GsAnswerItemMapper.class);
    private final GsTaskMapper taskMapper = mock(GsTaskMapper.class);
    private final GsReviewData reviewData = mock(GsReviewData.class);
    private final GsMockAiScorer scorer = new GsMockAiScorer();
    private final AtomicInteger executed = new AtomicInteger();
    private final TaskExecutor executor = r -> executed.incrementAndGet();
    private final List<GsAnswerItem> existing = new ArrayList<>();
    private GsTask task;
    private GsAnswerSheet sheet;

    @BeforeEach
    void setUp() {
        task = new GsTask();
        task.setTaskId(100L);
        task.setTenantId("100001");
        task.setVersionId(7L);
        sheet = new GsAnswerSheet();
        sheet.setSheetId(9L);
        when(reviewData.version(7L)).thenReturn(new GsReviewData.VersionInfo(7L,
            QuestionnaireSchemaParser.parse(QuestionnaireJson.read(SCHEMA)), "pass_rate"));
        when(reviewData.itemsBySheet(any())).thenAnswer(inv -> Map.of(9L, existing));
        when(taskMapper.selectById(100L)).thenReturn(task);
    }

    private GsAiDispatchService service(String mode) {
        return new GsAiDispatchService(itemMapper, taskMapper, reviewData, scorer, executor, mode);
    }

    private static GsAnswerItem visitor(String key, String json) {
        GsAnswerItem it = new GsAnswerItem();
        it.setQuestionKey(key);
        it.setLayer(GsAnswerLayer.VISITOR);
        it.setValue(json);
        it.setUpdateTime(new Date());
        return it;
    }

    private List<GsAnswerItem> inserted() {
        ArgumentCaptor<GsAnswerItem> c = ArgumentCaptor.forClass(GsAnswerItem.class);
        verify(itemMapper, org.mockito.Mockito.atLeast(0)).insert(c.capture());
        return c.getAllValues();
    }

    @Test
    void offModeFailsEveryAiQuestionImmediatelyAndStartsNothing() {
        existing.add(visitor("q_a", "\"o1\""));
        service("off").dispatch(task, sheet);
        List<GsAnswerItem> items = inserted();
        assertEquals(List.of("q_b", "q_c", "q_d", "q_hid", "q_img"), items.stream().map(GsAnswerItem::getQuestionKey).toList());
        assertTrue(items.stream().allMatch(i -> "failed".equals(i.getJudgeStatus()) && GsAnswerLayer.AI.equals(i.getLayer())));
        assertEquals(0, executed.get(), "off 模式不异步判定");
        verify(itemMapper).delete(any());
    }

    @Test
    void mockModeInsertsPendingAndStartsAsyncAfterCommit() {
        existing.add(visitor("q_a", "\"o1\""));
        existing.add(visitor("q_b", "\"有内容\""));
        service("mock").dispatch(task, sheet);
        List<GsAnswerItem> items = inserted();
        GsAnswerItem b = items.stream().filter(i -> "q_b".equals(i.getQuestionKey())).findFirst().orElseThrow();
        assertEquals("pending", b.getJudgeStatus());
        assertEquals(0, b.getJudgeAttempts());
        assertNotNull(b.getUpdateTime());
        // 没作答的文本题直接记 0 分，不调用 AI
        GsAnswerItem c = items.stream().filter(i -> "q_c".equals(i.getQuestionKey())).findFirst().orElseThrow();
        assertEquals("ok", c.getJudgeStatus());
        assertTrue(c.getValue().contains("\"judged\":0"));
        // 附件题交给 AI
        GsAnswerItem img = items.stream().filter(i -> "q_img".equals(i.getQuestionKey())).findFirst().orElseThrow();
        assertEquals("pending", img.getJudgeStatus());
        assertEquals(1, executed.get(), "事务提交后（单测里无事务即立即）提交一个异步任务");
    }

    @Test
    void hiddenAiQuestionGoesToCkInsteadOfZero() {
        existing.add(visitor("q_a", "\"o1\""));
        service("mock").dispatch(task, sheet);
        GsAnswerItem hid = inserted().stream().filter(i -> "q_hid".equals(i.getQuestionKey())).findFirst().orElseThrow();
        assertEquals("failed", hid.getJudgeStatus());
        assertTrue(hid.getComment().contains("CK"));
    }

    @Test
    void missingTaskMarksItemsFailedAndOtherSheetsStillProcessed() {
        GsAnswerItem orphan = pendingItem(0);
        orphan.setTaskId(999L);
        orphan.setSheetId(10L);
        orphan.setItemId(56L);
        when(taskMapper.selectById(999L)).thenReturn(null);
        existing.add(visitor("q_b", "\"有内容\""));
        assertEquals(2, service("mock").processItems(List.of(orphan, pendingItem(0))));
        verify(itemMapper, times(2)).update(isNull(), any(Wrapper.class));
    }

    @Test
    void sheetFailureDoesNotBlockOtherSheets() {
        GsAnswerItem bad = pendingItem(0);
        bad.setTaskId(998L);
        bad.setSheetId(11L);
        bad.setItemId(57L);
        when(taskMapper.selectById(998L)).thenThrow(new IllegalStateException("db"));
        existing.add(visitor("q_b", "\"有内容\""));
        assertEquals(1, service("mock").processItems(List.of(bad, pendingItem(0))));
        verify(itemMapper, times(1)).update(isNull(), any(Wrapper.class));
    }

    @Test
    void optionalAiQuestionIsNotDispatchedEvenWithAnAnswer() {
        reviewData.version(7L).schema().questions().get(1).required = false;
        existing.add(visitor("q_b", "\"有内容\""));
        service("mock").dispatch(task, sheet);
        assertEquals(List.of("q_c", "q_d", "q_hid", "q_img"), inserted().stream().map(GsAnswerItem::getQuestionKey).toList());
    }

    @Test
    void skippedQuestionsAreNotDispatched() {
        existing.add(visitor("q_a", "\"o2\""));
        service("mock").dispatch(task, sheet);
        // q_a=o2 跳到 q_d，跳过 q_b、q_c
        assertEquals(List.of("q_d", "q_hid", "q_img"), inserted().stream().map(GsAnswerItem::getQuestionKey).toList());
    }

    @Test
    void resultIsWrittenWithPendingCondition() {
        existing.add(visitor("q_a", "\"o1\""));
        GsAnswerItem pending = visitor("q_b", "\"x\"");
        pending.setItemId(55L);
        pending.setSheetId(9L);
        pending.setTaskId(100L);
        pending.setLayer(GsAnswerLayer.AI);
        pending.setJudgeStatus("pending");
        pending.setJudgeAttempts(0);
        existing.add(visitor("q_b", "\"有内容\""));
        assertEquals(1, service("mock").processItems(List.of(pending)));
        ArgumentCaptor<Wrapper<GsAnswerItem>> w = ArgumentCaptor.forClass(Wrapper.class);
        verify(itemMapper).update(isNull(), w.capture());
        Map<String, Object> params = params(w.getValue());
        assertTrue(params.containsValue("pending"), "写回带 judge_status = 'pending' 条件");
        assertTrue(params.containsValue("ok"));
        assertTrue(params.values().stream().anyMatch(v -> "{\"judged\":8.00}".equals(v)), params.toString());
    }

    @Test
    void failingMockWritesFailedImmediately() {
        scorer.setFailing(true);
        GsAnswerItem pending = pendingItem(0);
        existing.add(visitor("q_b", "\"有内容\""));
        service("mock").processItems(List.of(pending));
        ArgumentCaptor<Wrapper<GsAnswerItem>> w = ArgumentCaptor.forClass(Wrapper.class);
        verify(itemMapper).update(isNull(), w.capture());
        Map<String, Object> params = params(w.getValue());
        assertTrue(params.containsValue("failed"));
        assertFalse(params.containsValue("ok"));
    }

    @Test
    void throwingScorerStaysPendingThenFailsAfterMaxAttempts() {
        GsAiScorer throwing = r -> {
            throw new IllegalStateException("超时");
        };
        GsAiDispatchService svc = new GsAiDispatchService(itemMapper, taskMapper, reviewData, throwing, executor, "mock");
        existing.add(visitor("q_b", "\"有内容\""));
        svc.processItems(List.of(pendingItem(0)));
        svc.processItems(List.of(pendingItem(GsAiJudge.MAX_ATTEMPTS - 1)));
        ArgumentCaptor<Wrapper<GsAnswerItem>> w = ArgumentCaptor.forClass(Wrapper.class);
        verify(itemMapper, times(2)).update(isNull(), w.capture());
        Map<String, Object> first = params(w.getAllValues().get(0));
        Map<String, Object> second = params(w.getAllValues().get(1));
        // 第一次：仍是 pending（set 里的 pending 与条件里的 pending 共两个）
        assertEquals(2, first.values().stream().filter("pending"::equals).count());
        assertTrue(second.containsValue("failed"));
    }

    @Test
    void offModeRetryMarksPendingAsFailedWithoutCallingScorer() {
        GsAiScorer never = r -> {
            throw new AssertionError("不应调用");
        };
        GsAiDispatchService svc = new GsAiDispatchService(itemMapper, taskMapper, reviewData, never, executor, "off");
        existing.add(visitor("q_b", "\"有内容\""));
        svc.processItems(List.of(pendingItem(0)));
        verify(itemMapper, times(1)).update(isNull(), any(Wrapper.class));
        verify(itemMapper, never()).insert(any(GsAnswerItem.class));
    }

    /** 条件的参数是惰性生成的，先取一次 SQL 片段再读参数 */
    private static Map<String, Object> params(Wrapper<?> w) {
        w.getSqlSegment();
        return ((AbstractWrapper<?, ?, ?>) w).getParamNameValuePairs();
    }

    private static GsAnswerItem pendingItem(int attempts) {
        GsAnswerItem p = new GsAnswerItem();
        p.setItemId(55L);
        p.setSheetId(9L);
        p.setTaskId(100L);
        p.setQuestionKey("q_b");
        p.setLayer(GsAnswerLayer.AI);
        p.setJudgeStatus("pending");
        p.setJudgeAttempts(attempts);
        return p;
    }
}
