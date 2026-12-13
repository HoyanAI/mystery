package org.dromara.gs.questionnaire.domain.vo;

import io.github.linpeilie.annotations.AutoMapper;
import lombok.Data;
import org.dromara.gs.questionnaire.domain.GsProject;

import java.io.Serial;
import java.io.Serializable;
import java.util.Date;

/**
 * 项目返回对象
 *
 * @author jin
 */
@Data
@AutoMapper(target = GsProject.class)
public class GsProjectVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 项目编号 */
    private Long projectId;

    /** 项目名称 */
    private String projectName;

    /** 合同信息 */
    private String contractInfo;

    /** 状态：0 进行中，1 已归档 */
    private String status;

    /** 备注 */
    private String remark;

    /** 创建时间 */
    private Date createTime;
}
