package org.dromara.gs.questionnaire.domain.vo;

import cn.idev.excel.annotation.ExcelProperty;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serial;
import java.io.Serializable;

/**
 * 导题模板的一行。所有列按文本读取，由导题转换器逐行校验。列名与模板一致
 *
 * @author jin
 */
@Data
@NoArgsConstructor
// 导入不允许使用 @Accessors(chain = true)，否则找不到 set 方法
public class GsQuestionImportVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 模块 */
    @ExcelProperty(value = "模块")
    private String moduleName;

    /** 题目 */
    @ExcelProperty(value = "题目")
    private String title;

    /** 题型（中文） */
    @ExcelProperty(value = "题型")
    private String kind;

    /** 选项，用 | 分隔 */
    @ExcelProperty(value = "选项")
    private String options;

    /** 选项分值，用 | 分隔，与选项一一对应 */
    @ExcelProperty(value = "选项分值")
    private String optionScores;

    /** 分值（满分） */
    @ExcelProperty(value = "分值")
    private String score;

    /** 权重 */
    @ExcelProperty(value = "权重")
    private String weight;

    /** 必答：是/否 */
    @ExcelProperty(value = "必答")
    private String required;

    /** 评分来源：访问员、AI、CK */
    @ExcelProperty(value = "评分来源")
    private String scoreSource;

    /** 对访问员隐藏：是/否 */
    @ExcelProperty(value = "对访问员隐藏")
    private String hiddenFromVisitor;

    /** 对客户隐藏：是/否 */
    @ExcelProperty(value = "对客户隐藏")
    private String hiddenFromClient;
}
