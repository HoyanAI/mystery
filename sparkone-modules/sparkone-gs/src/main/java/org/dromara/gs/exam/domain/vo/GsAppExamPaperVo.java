package org.dromara.gs.exam.domain.vo;

import org.dromara.gs.exam.engine.ExamQuestion;

import java.util.List;

/**
 * 访问员端：正在进行的考试。题目不含答案、解析和分值
 *
 * @author jin
 */
public record GsAppExamPaperVo(Long attemptId, String target, String paperName, Integer attemptNo,
                               List<ExamQuestion.VisitorQuestion> questions) {
}
