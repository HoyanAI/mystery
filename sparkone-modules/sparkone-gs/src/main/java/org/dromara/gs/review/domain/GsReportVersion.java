package org.dromara.gs.review.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

import java.math.BigDecimal;

/**
 * 报告版本。租户级，只插入不修改；{@code (tenant_id, task_id, version_no)} 唯一
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_report_version")
public class GsReportVersion extends TenantEntity {

    /** 报告版本编号 */
    @TableId(value = "report_id")
    private Long reportId;
    private Long taskId;
    /** 版本号，从 1 起 */
    private Integer versionNo;
    /** 来源：release、appeal */
    private String source;
    /** 问卷版本 */
    private Long versionId;
    /** 每题最终值与来源层（jsonb，JSON 文本） */
    private String answers;
    /** 每题得分（jsonb） */
    private String questionScores;
    /** 模块分（jsonb） */
    private String moduleScores;
    /** 被跳过的题（jsonb） */
    private String skipped;
    private BigDecimal total;
    /** 计分模式 */
    private String scoreMode;
    private Long createdBy;
    /** 申诉改分产生的版本对应的申诉编号，放行版本为空 */
    private Long appealId;
}
