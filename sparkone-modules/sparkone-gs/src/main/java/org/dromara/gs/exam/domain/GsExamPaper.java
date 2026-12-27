package org.dromara.gs.exam.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

/**
 * 考试试卷（草稿所在）。租户级；通识试卷固定一份，存默认租户
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_exam_paper")
public class GsExamPaper extends TenantEntity {

    /** 试卷编号 */
    @TableId(value = "paper_id")
    private Long paperId;

    /** 归属：global、project */
    private String scope;

    /** 项目编号，通识考试为空 */
    private Long projectId;

    /** 试卷名称 */
    private String paperName;

    /** 草稿题目（jsonb，JSON 文本），含正确答案 */
    private String draftQuestions;

    /** 草稿材料编号（jsonb，JSON 文本） */
    private String draftMaterials;

    /** 及格线百分比 */
    private Integer passRate;

    /** 最多可考次数，0 不限 */
    private Integer maxAttempts;

    /** 是否打乱题目顺序 */
    private Boolean shuffle;

    /** 同版本通过后，本项目后续轮次是否免考 */
    private Boolean reusePassed;

    /** 草稿内容哈希 */
    private String draftHash;

    /** 最近发布的版本号，0 表示从未发布 */
    private Integer latestVersionNo;

    /** 状态：0 启用，1 停用 */
    private String status;

    /** 删除标志 */
    @TableLogic
    private String delFlag;
}
