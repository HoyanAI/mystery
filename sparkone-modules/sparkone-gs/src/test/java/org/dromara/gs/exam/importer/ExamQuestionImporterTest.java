package org.dromara.gs.exam.importer;

import cn.idev.excel.FastExcel;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.gs.exam.engine.ExamQuestion;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 考试导题
 */
@Tag("dev")
@Tag("prod")
class ExamQuestionImporterTest {

    private static GsExamQuestionImportVo row(String kind, String title, String options, String answer, String score) {
        GsExamQuestionImportVo vo = new GsExamQuestionImportVo();
        vo.setKind(kind);
        vo.setTitle(title);
        vo.setOptions(options);
        vo.setAnswer(answer);
        vo.setScore(score);
        return vo;
    }

    private static List<ExamQuestion> importRows(GsExamQuestionImportVo... rows) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        FastExcel.write(out, GsExamQuestionImportVo.class).sheet("题目").doWrite(List.of(rows));
        return ExamQuestionImporter.read(new ByteArrayInputStream(out.toByteArray()));
    }

    @Test
    void readsAllKindsFromWorkbook() {
        List<ExamQuestion> list = importRows(row("单选", "一", "甲|乙", "b", null),
            row("多选", "二", "甲｜乙｜丙", "C、A", "5"), row("判断", "三", null, "错误", "2"));
        assertEquals(List.of("o2"), list.get(0).answer());
        assertEquals(1, list.get(0).score());
        assertEquals(List.of("o1", "o3"), list.get(1).answer());
        assertEquals(5, list.get(1).score());
        assertEquals(List.of("false"), list.get(2).answer());
        assertEquals(3, list.stream().map(ExamQuestion::key).distinct().count());
    }

    @Test
    void anyBadRowRejectsAllAndNamesTheRow() {
        String message = assertThrows(ServiceException.class, () -> importRows(row("单选", "一", "甲|乙", "A", "1"),
            row("单选", "二", "甲|乙", "AB", "1"), row("填空", "三", null, "A", "1"), row("多选", "", "甲|乙", "D", "x")))
            .getMessage();
        assertTrue(message.contains("第 3 行：只能有一个正确答案"), message);
        assertTrue(message.contains("第 4 行：题型只能填"), message);
        assertTrue(message.contains("第 5 行：正确答案“D”不对"), message);
        assertTrue(!message.contains("第 2 行"), message);
    }

    @Test
    void rejectsNonWorkbook() {
        assertThrows(ServiceException.class, () -> ExamQuestionImporter.read(new ByteArrayInputStream("不是表格".getBytes())));
    }
}
