package org.dromara.gs.exam.domain.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;
import org.dromara.gs.exam.engine.ExamQuestion;

import java.util.Date;
import java.util.List;

/**
 * 访问员端：考试结果。未通过时只给出错题的题号和题干，通过后才有答案和解析
 *
 * @author jin
 */
@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class GsAppExamResultVo {

    private Long attemptId;
    private String target;
    private Integer attemptNo;
    private Integer score;
    private Integer totalScore;
    private Integer passRate;
    private Boolean passed;
    private Date submitTime;
    /** 错题，题号按本次考试的显示顺序 */
    private List<Wrong> wrong;
    /** 逐题回顾，仅通过后返回 */
    private List<Review> review;

    public record Wrong(int no, String title) {
    }

    public record Review(int no, String kind, String title, List<ExamQuestion.Option> options, List<String> answer,
                         List<String> chosen, String analysis) {
    }
}
