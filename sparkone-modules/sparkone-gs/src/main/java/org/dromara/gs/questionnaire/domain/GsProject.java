package org.dromara.gs.questionnaire.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

import java.util.Date;

/**
 * 项目。租户级
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_project")
public class GsProject extends TenantEntity {

    @TableId(value = "project_id")
    private Long projectId;

    /** 项目名称 */
    private String projectName;

    /** 合同信息 */
    private String contractInfo;

    /** 状态：0 进行中，1 已归档 */
    private String status;

    /** 备注 */
    private String remark;

    /** 删除标志 */
    @TableLogic
    private String delFlag;
}
