package org.dromara.gs.exam.engine;

import java.util.List;

/**
 * 考题。含正确答案和解析，只在服务端和后台使用；给访问员的内容用 {@link VisitorQuestion}
 *
 * @param key      题目标识，试卷内唯一，改版后保持不变
 * @param kind     题型：single 单选，multi 多选，judge 判断
 * @param title    题干
 * @param options  选项
 * @param answer   正确选项的值
 * @param score    分值
 * @param analysis 解析，可空
 * @author jin
 */
public record ExamQuestion(String key, String kind, String title, List<Option> options, List<String> answer,
                           Integer score, String analysis) {

    /** 选项 */
    public record Option(String value, String label) {
    }

    /** 下发给访问员的题目：没有答案、解析和分值 */
    public record VisitorQuestion(String key, String kind, String title, List<Option> options) {
    }

    public VisitorQuestion forVisitor() {
        return new VisitorQuestion(key, kind, title, options);
    }
}
