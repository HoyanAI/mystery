package org.dromara.gs.exam.domain.vo;

import lombok.Data;
import org.dromara.gs.exam.engine.ExamQuestion;

import java.util.Date;
import java.util.List;

/**
 * 试卷（后台）。列表不带题目和材料；详情带，且含正确答案，不能用于访问员端
 *
 * @author jin
 */
@Data
public class GsExamPaperVo {

    private Long paperId;
    private String scope;
    private Long projectId;
    private String paperName;
    private Integer passRate;
    private Integer maxAttempts;
    private Boolean shuffle;
    private Boolean reusePassed;
    /** 最近发布的版本号，0 表示从未发布 */
    private Integer latestVersionNo;
    /** 草稿是否有未发布的修改 */
    private Boolean changed;
    private String status;
    private Date updateTime;
    private List<ExamQuestion> questions;
    private List<GsExamMaterialVo> materials;
}
