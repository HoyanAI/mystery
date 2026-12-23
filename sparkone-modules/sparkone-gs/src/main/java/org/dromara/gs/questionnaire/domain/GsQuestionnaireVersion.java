package org.dromara.gs.questionnaire.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

import java.util.Date;

/**
 * 问卷版本。发布后不可改，只能停用。租户级
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_questionnaire_version")
public class GsQuestionnaireVersion extends TenantEntity {

    @TableId(value = "version_id")
    private Long versionId;

    /** 问卷编号 */
    private Long questionnaireId;

    /** 版本号 */
    private Integer versionNo;
    /** 可选显示名，版本编号始终由系统生成 */
    private String versionName;

    /** 计分模式 */
    private String scoreMode;

    /** 发布时的原始渲染结构（jsonb，以 JSON 文本读写） */
    private String renderSchema;

    /** 状态：0 可用，1 停用 */
    private String status;

    /** 发布人 */
    private Long publishedBy;

    /** 发布时间 */
    private Date publishedTime;
}
