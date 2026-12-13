package org.dromara.gs.questionnaire.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

import java.util.Date;

/**
 * 问卷（草稿所在）。租户级
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_questionnaire")
public class GsQuestionnaire extends TenantEntity {

    @TableId(value = "questionnaire_id")
    private Long questionnaireId;

    /** 所属项目 */
    private Long projectId;

    /** 问卷名称 */
    private String questionnaireName;

    /** 计分模式：pass_rate、weighted */
    private String scoreMode;

    /** 草稿结构（jsonb，以 JSON 文本读写） */
    private String draftSchema;

    /** 草稿内容哈希 */
    private String draftHash;

    /** 最近一次试填通过时的草稿哈希 */
    private String trialHash;

    /** 最近发布的版本号，0 表示从未发布 */
    private Integer latestVersionNo;

    /** 状态：0 启用，1 停用 */
    private String status;

    /** 删除标志 */
    @TableLogic
    private String delFlag;
}
