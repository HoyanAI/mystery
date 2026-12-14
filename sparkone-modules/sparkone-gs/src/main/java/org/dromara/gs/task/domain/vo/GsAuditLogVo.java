package org.dromara.gs.task.domain.vo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;
import org.dromara.common.translation.annotation.Translation;
import org.dromara.common.translation.constant.TransConstant;

import java.io.Serial;
import java.io.Serializable;
import java.util.Date;

/**
 * 审计日志返回对象。beforeValue、afterValue 是 JSON 文本
 *
 * @author jin
 */
@Data
public class GsAuditLogVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private String action;
    private String reason;
    /** 操作人编号，供翻译用 */
    @JsonIgnore
    private Long operator;
    @Translation(type = TransConstant.USER_ID_TO_NAME, mapper = "operator")
    private String operatorName;
    private Date operTime;
    private String beforeValue;
    private String afterValue;
}
