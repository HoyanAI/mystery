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

    /** 执行中轮次数（仅分页，有轮次列表权限才返回） */
    private Long runningRoundCount;

    /** 已放行任务数（仅分页，有任务列表权限才返回） */
    private Long releasedTaskCount;

    /** 全部任务数，包含已取消（仅分页，有任务列表权限才返回） */
    private Long taskCount;

    /** 创建时间 */
    private Date createTime;
}
