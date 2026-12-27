package org.dromara.gs.round.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

import java.time.LocalDate;
import java.util.Date;

/**
 * 轮次。租户级
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_round")
public class GsRound extends TenantEntity {

    /** 轮次编号 */
    @TableId(value = "round_id")
    private Long roundId;

    /** 项目 */
    private Long projectId;

    /** 轮次名称 */
    private String roundName;

    /** 问卷版本 */
    private Long versionId;

    /** 开始日期 */
    private LocalDate startDate;

    /** 结束日期 */
    private LocalDate endDate;

    /** 是否要求准入 */
    private Boolean admissionRequired;

    /** 本轮考试的试卷版本，空表示没有配置考试 */
    private Long examVersionId;

    /** 状态，见 GsRoundStatus */
    private String status;

    /** 发布时复制的租户配置（jsonb，JSON 文本） */
    private String configSnapshot;

    /** 发布人 */
    private Long publishedBy;

    /** 发布时间 */
    private Date publishedTime;

    /** 完结时间 */
    private Date finishedTime;

    /** 删除标志 */
    @TableLogic
    private String delFlag;
}
