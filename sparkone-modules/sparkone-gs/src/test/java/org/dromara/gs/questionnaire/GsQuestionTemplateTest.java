package org.dromara.gs.questionnaire;

import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.excel.utils.ExcelUtil;
import org.dromara.gs.questionnaire.controller.GsQuestionnaireController;
import org.dromara.gs.questionnaire.domain.vo.GsQuestionImportVo;
import org.dromara.gs.questionnaire.engine.QuestionnaireSchemaParser;
import org.dromara.gs.questionnaire.importer.GsQuestionImportListener;
import org.dromara.gs.questionnaire.service.IGsQuestionnaireService;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

/** 下载实际模板，用生产导入链路读取工作簿，不连接数据库。 */
@Tag("dev")
@Tag("prod")
class GsQuestionTemplateTest {

    private static final List<String> HEADERS = List.of("模块", "题目", "题型", "选项", "选项分值", "分值",
        "权重", "必答", "评分来源", "对访问员隐藏", "对客户隐藏");

    @Test
    void downloadHasThreeSheetsAndSupportedDropdowns() throws IOException {
        try (var book = new XSSFWorkbook(new ByteArrayInputStream(download()))) {
            assertEquals(3, book.getNumberOfSheets());
            assertEquals("题目录入", book.getSheetName(0));
            assertEquals("填写说明", book.getSheetName(1));
            assertEquals("填写示例", book.getSheetName(2));
            var header = book.getSheetAt(0).getRow(0);
            assertEquals(HEADERS.size(), header.getLastCellNum());
            for (int i = 0; i < HEADERS.size(); i++) {
                assertEquals(HEADERS.get(i), header.getCell(i).getStringCellValue());
            }
            assertDropdown(book, "C2:C501", "单选", "多选", "单行文本", "多行文本", "数值", "评分",
                "滑块", "日期", "时间", "图片", "音频", "视频", "文档");
            assertDropdown(book, "I2:I501", "访问员", "AI", "CK");
            for (String range : List.of("H2:H501", "J2:J501", "K2:K501")) {
                assertDropdown(book, range, "是", "否");
            }
        }
    }

    @Test
    void blankEntrySheetDoesNotImportInstructionsOrExamples() throws IOException {
        byte[] bytes = download();
        var listener = new GsQuestionImportListener(null);
        var error = assertThrows(ServiceException.class, () -> read(bytes, listener));
        assertTrue(error.getMessage().contains("没有可导入的数据"), error.getMessage());
        assertNull(listener.getResult());
    }

    @Test
    void examplesPastedIntoFirstSheetImportOnlyOnce() throws IOException {
        var listener = new GsQuestionImportListener(null);
        read(filledTemplate(false), listener);
        var result = listener.getResult();
        assertEquals(14, result.questionCount());
        assertEquals(5, result.moduleCount());
        var schema = result.schema();
        assertEquals(1.5, schema.at("/2/children/0/gs/weight").doubleValue());
        assertEquals("rate", schema.at("/2/children/2/type").stringValue());
        var slider = schema.at("/2/children/3");
        assertEquals("slider", slider.path("type").stringValue());
        assertEquals("rating", slider.at("/gs/kind").stringValue());
        assertEquals(5, slider.at("/gs/maxRating").intValue());
        assertEquals(5, slider.at("/gs/score").intValue());
        assertTrue(slider.at("/gs/required").booleanValue());
        assertEquals("ck", schema.at("/4/children/0/gs/scoreSource").stringValue());
        assertTrue(schema.at("/4/children/0/gs/hiddenFromVisitor").booleanValue());
        var problems = QuestionnaireSchemaParser.parse(schema).problems();
        assertTrue(problems.isEmpty(), problems.toString());
    }

    @Test
    void invalidKindRejectsEntireBatchWithExcelRowNumber() throws IOException {
        byte[] bytes = filledTemplate(true);
        var listener = new GsQuestionImportListener(null);
        var error = assertThrows(ServiceException.class, () -> read(bytes, listener));
        assertTrue(error.getMessage().contains("第 10 行"), error.getMessage());
        assertTrue(error.getMessage().contains("未知题型"), error.getMessage());
        assertNull(listener.getResult());
    }

    private static byte[] download() throws IOException {
        var response = new MockHttpServletResponse();
        new GsQuestionnaireController(mock(IGsQuestionnaireService.class)).importTemplate(response);
        return response.getContentAsByteArray();
    }

    private static void assertDropdown(XSSFWorkbook book, String range, String... expected) {
        var validation = book.getSheetAt(0).getDataValidations().stream()
            .filter(v -> v.getRegions().getCellRangeAddress(0).formatAsString().equals(range))
            .findFirst().orElseThrow(() -> new AssertionError("缺少下拉列表 " + range));
        assertArrayEquals(expected, validation.getValidationConstraint().getExplicitListValues(), range);
    }

    private static byte[] filledTemplate(boolean invalidKind) throws IOException {
        try (var book = new XSSFWorkbook(new ByteArrayInputStream(download()))) {
            var entry = book.getSheetAt(0);
            // 仅粘贴示例 B6:L19 的值到录入页 A2:K15，保留数值单元格类型。
            for (int i = 0; i < 14; i++) {
                var source = book.getSheetAt(2).getRow(i + 5);
                var target = entry.getRow(i + 1);
                for (int j = 0; j < HEADERS.size(); j++) {
                    var value = source.getCell(j + 1, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
                    if (value == null) {
                        continue;
                    }
                    var cell = target.getCell(j, Row.MissingCellPolicy.CREATE_NULL_AS_BLANK);
                    if (value.getCellType() == CellType.NUMERIC) {
                        cell.setCellValue(value.getNumericCellValue());
                    } else {
                        cell.setCellValue(value.getStringCellValue());
                    }
                }
            }
            if (invalidKind) {
                entry.getRow(9).getCell(2).setCellValue("未知题型");
            }
            book.setActiveSheet(2);
            var output = new ByteArrayOutputStream();
            book.write(output);
            return output.toByteArray();
        }
    }

    private static void read(byte[] bytes, GsQuestionImportListener listener) {
        ExcelUtil.importExcel(new ByteArrayInputStream(bytes), GsQuestionImportVo.class, listener);
    }
}
