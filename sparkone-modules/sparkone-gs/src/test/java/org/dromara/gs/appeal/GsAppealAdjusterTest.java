package org.dromara.gs.appeal;

import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.answer.GsAnswerLayer;
import org.dromara.gs.appeal.GsAppealAdjuster.Change;
import org.dromara.gs.appeal.domain.bo.GsAppealAdjustBo;
import org.dromara.gs.questionnaire.engine.QuestionnaireJson;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchema;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchemaParser;
import org.dromara.gs.review.FinalAnswerComposer;
import org.dromara.gs.review.FinalAnswerComposer.LayerItem;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 改分内容校验、申诉层合并、改分后的合成与重算（申诉层最优先），以及预览叠加不改动原数据
 */
@Tag("dev")
@Tag("prod")
class GsAppealAdjusterTest {

    /**
     * q_a 单选（visitor 计分 10，o2 跳到 q_c 即跳过 q_b）；q_b 文本 AI 计分 10；q_c 文本 CK 计分 20；q_i 附件。
     * pass_rate：总分母 40（被跳过的题不计入）
     */
    private static final String SCHEMA = """
        [{"type":"gsModule","field":"m_1","title":"模块","children":[
          {"type":"radio","field":"q_a","title":"A","options":[{"label":"是","value":"o1","score":10},{"label":"否","value":"o2","score":0}],
           "gs":{"kind":"single","score":10,"required":true,"scoreSource":"visitor","jumps":{"o2":"q_c"}}},
          {"type":"input","field":"q_b","title":"B","gs":{"kind":"text","score":10,"required":true,"scoreSource":"ai"}},
          {"type":"input","field":"q_c","title":"C","gs":{"kind":"text","score":20,"required":true,"scoreSource":"ck"}},
          {"type":"gsAttachment","field":"q_i","title":"照片","gs":{"kind":"image"}}
        ]}]
        """;

    private final QuestionnaireSchema schema = QuestionnaireSchemaParser.parse(QuestionnaireJson.read(SCHEMA));

    private static GsAppealAdjustBo.Item item(String key, Object judged, Object value) {
        GsAppealAdjustBo.Item i = new GsAppealAdjustBo.Item();
        i.setQuestionKey(key);
        i.setJudged(judged == null ? null : new BigDecimal(judged.toString()));
        i.setValue(value);
        return i;
    }

    private static Map<String, List<LayerItem>> base() {
        Map<String, List<LayerItem>> m = new HashMap<>();
        m.put("q_a", List.of(new LayerItem(GsAnswerLayer.VISITOR, null, "o1", 1)));
        m.put("q_b", List.of(new LayerItem(GsAnswerLayer.VISITOR, null, "文本B", 1),
            new LayerItem(GsAnswerLayer.AI, "ok", Map.of("judged", 8), 0)));
        m.put("q_c", List.of(new LayerItem(GsAnswerLayer.VISITOR, null, "文本C", 1),
            new LayerItem(GsAnswerLayer.CK, null, Map.of("judged", 15), 5)));
        return m;
    }

    private FinalAnswerComposer.Result compose(Map<String, List<LayerItem>> layers) {
        return FinalAnswerComposer.compose(schema, layers, "pass_rate");
    }

    @Test
    void optionalQuestionsRejectScoreChangesAndKeepTheAnswer() {
        schema.questions().get(1).required = false;
        assertThrows(ServiceException.class, () -> GsAppealAdjuster.validate(schema, List.of(item("q_b", 9, null))));
        var result = compose(base());
        assertEquals("文本B", result.questions().get("q_b").answer());
        assertNull(result.questions().get("q_b").earned());
    }

    @Test
    void validateAcceptsJudgedAndValue() {
        List<Change> r = GsAppealAdjuster.validate(schema, List.of(item("q_b", "9.5", null), item("q_a", null, "o2")));
        assertEquals(2, r.size());
        assertEquals(0, new BigDecimal("9.5").compareTo(r.get(0).judged()));
        assertNull(r.get(0).value());
        assertEquals("o2", r.get(1).value());
        assertNull(r.get(1).judged());
    }

    @Test
    void validateRejectsBadItems() {
        assertThrows(ServiceException.class, () -> GsAppealAdjuster.validate(schema, List.of()));
        assertThrows(ServiceException.class, () -> GsAppealAdjuster.validate(schema, null));
        // 未知题
        assertThrows(ServiceException.class, () -> GsAppealAdjuster.validate(schema, List.of(item("q_x", 1, null))));
        // 重复
        assertThrows(ServiceException.class, () -> GsAppealAdjuster.validate(schema, List.of(item("q_b", 1, null), item("q_b", 2, null))));
        // 两个都空
        assertThrows(ServiceException.class, () -> GsAppealAdjuster.validate(schema, List.of(item("q_b", null, null))));
        // 判定得分越界、超过 2 位小数、访问员计分题不能判定
        assertThrows(ServiceException.class, () -> GsAppealAdjuster.validate(schema, List.of(item("q_b", "10.01", null))));
        assertThrows(ServiceException.class, () -> GsAppealAdjuster.validate(schema, List.of(item("q_b", "-1", null))));
        assertThrows(ServiceException.class, () -> GsAppealAdjuster.validate(schema, List.of(item("q_b", "1.555", null))));
        assertThrows(ServiceException.class, () -> GsAppealAdjuster.validate(schema, List.of(item("q_a", "5", null))));
        // 选项不存在、附件题不能改
        assertThrows(ServiceException.class, () -> GsAppealAdjuster.validate(schema, List.of(item("q_a", null, "o9"))));
        ServiceException e = assertThrows(ServiceException.class,
            () -> GsAppealAdjuster.validate(schema, List.of(item("q_i", null, "x"))));
        assertTrue(e.getMessage().contains("附件题"));
    }

    @Test
    void mergeKeepsUntouchedKeys() {
        Change onlyValue = new Change("q_c", null, "新答案", null);
        Map<String, Object> merged = GsAppealAdjuster.merge(Map.of("judged", 12), onlyValue);
        assertEquals(12, merged.get("judged"));
        assertEquals("新答案", merged.get("value"));
        Change onlyJudged = new Change("q_c", new BigDecimal("3"), null, null);
        Map<String, Object> merged2 = GsAppealAdjuster.merge(Map.of("judged", 12, "value", "旧"), onlyJudged);
        assertEquals(new BigDecimal("3"), merged2.get("judged"));
        assertEquals("旧", merged2.get("value"));
        assertEquals(1, GsAppealAdjuster.merge(null, onlyJudged).size());
    }

    @Test
    void appealJudgedOverridesCkAndAiAndRecomputes() {
        // 调整前 (10 + 8 + 15) / 40 = 82.5
        FinalAnswerComposer.Result before = compose(base());
        assertEquals(82.5, before.total(), 1e-9);
        List<Change> changes = GsAppealAdjuster.validate(schema, List.of(item("q_b", "10", null), item("q_c", "20", null)));
        Map<String, List<LayerItem>> layers = GsAppealAdjuster.overlay(base(), Map.of(), changes, 99);
        FinalAnswerComposer.Result after = compose(layers);
        assertTrue(after.complete());
        // (10 + 10 + 20) / 40
        assertEquals(100.0, after.total(), 1e-9);
        assertEquals(GsAnswerLayer.APPEAL, after.questions().get("q_b").layer());
        assertEquals(GsAnswerLayer.APPEAL, after.questions().get("q_c").layer());
        assertEquals(0, new BigDecimal("10").compareTo(after.questions().get("q_b").judged()));
        // 原数据不被改动
        assertEquals(82.5, compose(base()).total(), 1e-9);
    }

    @Test
    void appealValueChangesJumpAndVisitorScore() {
        // 访问员答 o2 得 0 分且跳过 q_b：(0 + 15) / 30 = 50
        Map<String, List<LayerItem>> layers = base();
        layers.put("q_a", List.of(new LayerItem(GsAnswerLayer.VISITOR, null, "o2", 1)));
        assertEquals(50.0, compose(layers).total(), 1e-9);
        // 申诉把 q_a 改为 o1：不再跳过 q_b，访问员计分题得 10 分 → (10 + 8 + 15) / 40
        List<Change> changes = GsAppealAdjuster.validate(schema, List.of(item("q_a", null, "o1")));
        FinalAnswerComposer.Result r = compose(GsAppealAdjuster.overlay(layers, Map.of(), changes, 99));
        assertEquals(82.5, r.total(), 1e-9);
        assertFalse(r.skipped().contains("q_b"));
        assertEquals("o1", r.questions().get("q_a").answer());
        assertEquals(GsAnswerLayer.APPEAL, r.questions().get("q_a").layer());
    }

    @Test
    void valueChangeThatUnskipsJudgeQuestionWithoutJudgementIsIncomplete() {
        Map<String, List<LayerItem>> layers = new HashMap<>();
        layers.put("q_a", List.of(new LayerItem(GsAnswerLayer.VISITOR, null, "o2", 1)));
        layers.put("q_c", List.of(new LayerItem(GsAnswerLayer.CK, null, Map.of("judged", 15), 5)));
        assertTrue(compose(layers).complete());
        List<Change> changes = GsAppealAdjuster.validate(schema, List.of(item("q_a", null, "o1")));
        FinalAnswerComposer.Result r = compose(GsAppealAdjuster.overlay(layers, Map.of(), changes, 99));
        assertEquals(List.of("q_b"), r.missing());
        ServiceException e = assertThrows(ServiceException.class, () -> GsAppealAdjuster.requireComplete(schema, r));
        assertTrue(e.getMessage().contains("「B」"), e.getMessage());
        // 同时给 q_b 判定则完整
        List<Change> both = GsAppealAdjuster.validate(schema, List.of(item("q_a", null, "o1"), item("q_b", "6", null)));
        FinalAnswerComposer.Result ok = compose(GsAppealAdjuster.overlay(layers, Map.of(), both, 99));
        assertTrue(ok.complete());
        // (10 + 6 + 15) / 40
        assertEquals(77.5, ok.total(), 1e-9);
    }

    @Test
    void overlayReplacesExistingAppealLayerAndMerges() {
        Map<String, List<LayerItem>> layers = base();
        List<LayerItem> q = new ArrayList<>(layers.get("q_c"));
        q.add(new LayerItem(GsAnswerLayer.APPEAL, null, Map.of("judged", 18), 7));
        layers.put("q_c", q);
        // 已有申诉层判定 18；这次只改答案，判定保留
        List<Change> changes = GsAppealAdjuster.validate(schema, List.of(item("q_c", null, "修正后的文本")));
        Map<String, Object> existing = Map.of("q_c", Map.of("judged", 18));
        Map<String, List<LayerItem>> out = GsAppealAdjuster.overlay(layers, existing, changes, 99);
        List<LayerItem> items = out.get("q_c");
        assertEquals(1, items.stream().filter(i -> GsAnswerLayer.APPEAL.equals(i.layer())).count());
        FinalAnswerComposer.Result r = compose(out);
        assertEquals("修正后的文本", r.questions().get("q_c").answer());
        assertEquals(0, new BigDecimal("18").compareTo(r.questions().get("q_c").judged()));
        // 输入的 layers 里原来的申诉层未被改
        assertEquals(1, layers.get("q_c").stream().filter(i -> GsAnswerLayer.APPEAL.equals(i.layer())).count());
        assertEquals(7L, layers.get("q_c").stream().filter(i -> GsAnswerLayer.APPEAL.equals(i.layer())).findFirst().orElseThrow().time());
    }
}
