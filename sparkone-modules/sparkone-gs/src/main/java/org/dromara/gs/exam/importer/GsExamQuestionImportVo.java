package org.dromara.gs.exam.importer;

import cn.idev.excel.annotation.ExcelProperty;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 考试导题模板的一行。所有列按文本读取，由 {@link ExamQuestionImporter} 逐行校验
 *
 * @author jin
 */
@Data
@NoArgsConstructor
// 导入不允许使用 @Accessors(chain = true)，否则找不到 set 方法
public class GsExamQuestionImportVo {

    @ExcelProperty("题型")
    private String kind;

    @ExcelProperty("题目")
    private String title;

    /** 用 | 分隔，判断题不填 */
    @ExcelProperty("选项")
    private String options;

    /** 单选、多选填选项序号字母，如 A 或 ACD；判断题填 正确 或 错误 */
    @ExcelProperty("正确答案")
    private String answer;

    /** 默认 1 */
    @ExcelProperty("分值")
    private String score;

    @ExcelProperty("解析")
    private String analysis;
}
