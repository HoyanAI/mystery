package org.dromara.gs.report.service;

import org.dromara.gs.questionnaire.engine.QuestionnaireSchema;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchemaParser;
import org.dromara.gs.report.domain.vo.GsReportDetailVo;
import org.dromara.gs.report.domain.vo.GsReportSummaryVo;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 单店报告的模块与题目组装（客户隐藏题过滤、答案显示、跳过）与汇总行计算
 */
@Tag("dev")
@Tag("prod")
class GsReportServiceTest {

    private static final String SCHEMA = "[{\"type\":\"gsModule\",\"field\":\"m_1\",\"title\":\"迎宾\",\"children\":["
        + "{\"type\":\"radio\",\"field\":\"q_1\",\"title\":\"是否问好\",\"options\":["
        + "{\"label\":\"是\",\"value\":\"o1\",\"score\":10},{\"label\":\"否\",\"value\":\"o2\",\"score\":0}],"
        + "\"gs\":{\"kind\":\"single\",\"score\":10,\"scoreSource\":\"visitor\"}},"
        + "{\"type\":\"input\",\"field\":\"q_2\",\"title\":\"内部备注\",\"gs\":{\"kind\":\"text\",\"hiddenFromClient\":true}},"
        + "{\"type\":\"input\",\"field\":\"q_3\",\"title\":\"整体印象\",\"gs\":{\"kind\":\"text\",\"score\":5,\"scoreSource\":\"ck\"}}"
        + "]},"
        + "{\"type\":\"gsModule\",\"field\":\"m_2\",\"title\":\"收银\",\"children\":["
        + "{\"type\":\"input\",\"field\":\"q_4\",\"title\":\"仅员工可见\",\"gs\":{\"kind\":\"text\",\"hiddenFromClient\":true}}"
        + "]}]";

    private static final GsReportAccess.Scope STAFF = new GsReportAccess.Scope(null, true, true);
    private static final GsReportAccess.Scope CLIENT = new GsReportAccess.Scope(Set.of(1L), false, true);

    private static List<GsReportDetailVo.ModuleRow> build(boolean staff, Set<String> skipped) {
        QuestionnaireSchema schema = QuestionnaireSchemaParser.parse(SCHEMA);
        Map<String, Object> answers = new HashMap<>();
        answers.put("q_1", Map.of("value", "o1", "judged", 0, "layer", "visitor", "skipped", false));
        answers.put("q_2", Map.of("value", "内部话"));
        answers.put("q_3", Map.of("judged", 4, "layer", "ck"));
        answers.put("q_4", Map.of("value", "x"));
        Map<String, Object> scores = Map.of("q_1", 10, "q_3", 4.0);
        Map<String, Object> moduleScores = Map.of("m_1", 14, "m_2", 0);
        return GsReportService.buildModules(schema, answers, scores, moduleScores, skipped, Map.of(), staff ? STAFF : CLIENT);
    }

    @Test
    void clientDoesNotSeeHiddenQuestionsButKeepsModuleScores() {
        List<GsReportDetailVo.ModuleRow> modules = build(false, Set.of());
        assertEquals(2, modules.size());
        GsReportDetailVo.ModuleRow m1 = modules.get(0);
        assertEquals(List.of("q_1", "q_3"), m1.getQuestions().stream().map(GsReportDetailVo.QuestionRow::getQuestionKey).toList());
        // 模块分不因隐藏题而改变
        assertEquals(0, new BigDecimal("14").compareTo(m1.getScore()));
        // 模块里的题全部对客户隐藏：模块保留，题目为空
        assertTrue(modules.get(1).getQuestions().isEmpty());
        // 客户拿不到标记字段
        assertNull(m1.getQuestions().get(0).getHiddenFromClient());
    }

    @Test
    void staffSeesHiddenQuestionsWithMarker() {
        List<GsReportDetailVo.ModuleRow> modules = build(true, Set.of());
        GsReportDetailVo.ModuleRow m1 = modules.get(0);
        assertEquals(List.of("q_1", "q_2", "q_3"), m1.getQuestions().stream().map(GsReportDetailVo.QuestionRow::getQuestionKey).toList());
        assertEquals(Boolean.FALSE, m1.getQuestions().get(0).getHiddenFromClient());
        assertEquals(Boolean.TRUE, m1.getQuestions().get(1).getHiddenFromClient());
        assertEquals(1, modules.get(1).getQuestions().size());
    }

    @Test
    void answerTextAndScores() {
        GsReportDetailVo.ModuleRow m1 = build(false, Set.of()).get(0);
        GsReportDetailVo.QuestionRow q1 = m1.getQuestions().get(0);
        assertEquals("是", q1.getAnswerText());
        assertEquals(0, new BigDecimal("10").compareTo(q1.getScore()));
        assertEquals(0, new BigDecimal("10").compareTo(q1.getMaxScore()));
        // 判定题只有判定得分：不显示文字，只显示得分
        GsReportDetailVo.QuestionRow q3 = m1.getQuestions().get(1);
        assertNull(q3.getAnswerText());
        assertEquals(0, new BigDecimal("4").compareTo(q3.getScore()));
    }

    @Test
    void optionalAnswerWithoutSnapshotScoreHasNoMaximumAndOldScoresArePreserved() {
        var schema = QuestionnaireSchemaParser.parse(SCHEMA);
        var modules = GsReportService.buildModules(schema, Map.of("q_1", Map.of("value", "o1")),
            Map.of(), Map.of(), Set.of(), Map.of(), CLIENT);
        var q = modules.getFirst().getQuestions().getFirst();
        assertEquals("是", q.getAnswerText());
        assertNull(q.getScore());
        assertNull(q.getMaxScore());
        var historical = build(false, Set.of()).getFirst().getQuestions().getFirst();
        assertEquals(10, historical.getScore().intValueExact());
        assertEquals(10, historical.getMaxScore().intValueExact());
    }

    @Test
    void skippedQuestionHasNoScoreOrText() {
        GsReportDetailVo.ModuleRow m1 = build(false, Set.of("q_1")).get(0);
        GsReportDetailVo.QuestionRow q1 = m1.getQuestions().get(0);
        assertTrue(q1.getSkipped());
        assertNull(q1.getScore());
        assertNull(q1.getAnswerText());
        assertFalse(m1.getSkipped());
        // 模块内所有题都被跳过：模块标记为跳过
        assertTrue(build(true, Set.of("q_1", "q_2", "q_3")).get(0).getSkipped());
    }

    @Test
    void summaryRowRatesAndAverage() {
        Map<String, Object> raw = new HashMap<>();
        raw.put("k", "华东");
        raw.put("task_count", 3L);
        raw.put("released_count", 2L);
        raw.put("avg_total", new BigDecimal("83.3333333"));
        raw.put("pass_count", 1L);
        GsReportSummaryVo.Row row = GsReportService.summaryRow(raw, "华东");
        assertEquals(new BigDecimal("66.67"), row.getCompletionRate());
        assertEquals(new BigDecimal("83.33"), row.getAvgTotal());
        assertEquals(new BigDecimal("50.00"), row.getPassRate());
        assertEquals(1L, row.getPassCount());
        assertEquals(3L, row.getTaskCount());
    }

    @Test
    void summaryRowWithoutReleasedTasksHasNullRates() {
        Map<String, Object> raw = new HashMap<>();
        raw.put("k", "all");
        raw.put("task_count", 4L);
        raw.put("released_count", 0L);
        raw.put("avg_total", null);
        raw.put("pass_count", 0L);
        GsReportSummaryVo.Row row = GsReportService.summaryRow(raw, "全国");
        assertEquals(new BigDecimal("0.00"), row.getCompletionRate());
        assertNull(row.getAvgTotal());
        assertNull(row.getPassRate());

        raw.put("task_count", 0L);
        assertNull(GsReportService.summaryRow(raw, "全国").getCompletionRate());
    }

    @Test
    void moduleScoreText() {
        Map<String, String> titles = Map.of("m_1", "迎宾", "m_2", "收银");
        assertEquals("迎宾：90；收银：80.5",
            GsReportService.moduleScoreText("{\"m_1\":90.0,\"m_2\":80.5,\"m_3\":null}", titles));
        assertEquals("", GsReportService.moduleScoreText(null, titles));
    }

    @Test
    void maskedAttachmentsForClient() {
        GsReportDetailVo.AttachmentRow audio = new GsReportDetailVo.AttachmentRow();
        audio.setAttachmentId(1L);
        audio.setFileName("secret.mp3");
        audio.setFileSize(123L);
        audio.setContentType("audio/mpeg");
        audio.setAudio(true);
        GsReportDetailVo.AttachmentRow image = new GsReportDetailVo.AttachmentRow();
        image.setAttachmentId(2L);
        image.setFileName("a.jpg");
        image.setFileSize(9L);
        image.setContentType("image/jpeg");
        image.setAudio(false);
        // 客户：录音关、附件开
        GsReportDetailVo.AttachmentRow a = GsReportService.maskAttachment(audio, CLIENT);
        assertFalse(a.getAllowed());
        assertEquals("录音", a.getFileName());
        assertNull(a.getFileSize());
        GsReportDetailVo.AttachmentRow i = GsReportService.maskAttachment(image, CLIENT);
        assertTrue(i.getAllowed());
        assertEquals("a.jpg", i.getFileName());
        // 附件关：图片被遮蔽成“附件”
        GsReportDetailVo.AttachmentRow i2 = GsReportService.maskAttachment(image,
            new GsReportAccess.Scope(Set.of(1L), true, false));
        assertEquals("附件", i2.getFileName());
        assertNull(i2.getFileSize());
        // 员工恒为 true
        GsReportDetailVo.AttachmentRow s = GsReportService.maskAttachment(audio, STAFF);
        assertTrue(s.getAllowed());
        assertEquals("secret.mp3", s.getFileName());
    }

    @Test
    void moduleSkippedOnlyCountsVisibleQuestionsAndSkippedHasNoAttachments() {
        // m_2 的题全部对客户隐藏：客户看来没有可见题，不算整体跳过；员工看 q_4 被跳过则整体跳过
        assertFalse(build(false, Set.of("q_4")).get(1).getSkipped());
        assertTrue(build(true, Set.of("q_4")).get(1).getSkipped());
        // m_1 里 q_2 隐藏：客户只要 q_1、q_3 都跳过即整体跳过
        assertTrue(build(false, Set.of("q_1", "q_3")).get(0).getSkipped());
        GsReportDetailVo.AttachmentRow att = new GsReportDetailVo.AttachmentRow();
        att.setAttachmentId(1L);
        att.setFileName("a.jpg");
        att.setAudio(false);
        QuestionnaireSchema schema = QuestionnaireSchemaParser.parse(SCHEMA);
        List<GsReportDetailVo.ModuleRow> rows = GsReportService.buildModules(schema, new HashMap<>(), Map.of(), Map.of(),
            Set.of("q_1"), Map.of("q_1", List.of(att), "q_3", List.of(att)), STAFF);
        assertTrue(rows.get(0).getQuestions().get(0).getAttachments().isEmpty());
        assertEquals(1, rows.get(0).getQuestions().get(2).getAttachments().size());
    }
}
