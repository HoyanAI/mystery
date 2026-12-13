package org.dromara.gs.questionnaire.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

import java.util.Date;

/**
 * 版本的模块（题目表）。租户级
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_q_module")
public class GsQModule extends TenantEntity {

    @TableId(value = "module_id")
    private Long moduleId;

    /** 版本编号 */
    private Long versionId;

    /** 模块标识 */
    private String moduleKey;

    /** 标题 */
    private String title;

    /** 顺序 */
    private Integer sort;
}
