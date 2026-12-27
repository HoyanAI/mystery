package org.dromara.gs.exam.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

import java.util.Date;

/**
 * 考试试卷版本，发布后不可改。租户级
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_exam_paper_version")
public class GsExamPaperVersion extends TenantEntity {

    /** 版本编号 */
    @TableId(value = "version_id")
    private Long versionId;

    /** 试卷编号 */
    private Long paperId;

    /** 版本号 */
    private Integer versionNo;

    /** 题目快照（jsonb，JSON 文本），含正确答案 */
    private String questions;

    /** 材料编号快照（jsonb，JSON 文本） */
    private String materials;

    /** 及格线百分比 */
    private Integer passRate;

    /** 最多可考次数，0 不限 */
    private Integer maxAttempts;

    /** 是否打乱题目顺序 */
    private Boolean shuffle;

    /** 发布时的草稿哈希 */
    private String contentHash;

    /** 发布人 */
    private Long publishedBy;

    /** 发布时间 */
    private Date publishedTime;
}
