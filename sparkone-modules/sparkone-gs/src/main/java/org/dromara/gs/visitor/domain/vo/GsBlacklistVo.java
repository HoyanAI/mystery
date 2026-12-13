package org.dromara.gs.visitor.domain.vo;

import cn.idev.excel.annotation.ExcelIgnoreUnannotated;
import io.github.linpeilie.annotations.AutoMapper;
import lombok.Data;
import org.dromara.common.translation.annotation.Translation;
import org.dromara.common.translation.constant.TransConstant;
import org.dromara.common.sensitive.annotation.Sensitive;
import org.dromara.common.sensitive.core.SensitiveStrategy;
import org.dromara.gs.visitor.domain.GsBlacklist;

import java.io.Serial;
import java.io.Serializable;
import java.util.Date;

/**
 * 平台黑名单（后台）。身份证号按审核权限脱敏
 *
 * @author jin
 */
@Data
@ExcelIgnoreUnannotated
@AutoMapper(target = GsBlacklist.class)
public class GsBlacklistVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 黑名单编号 */
    private Long blacklistId;

    /** 身份证号 */
    @Sensitive(strategy = SensitiveStrategy.ID_CARD, perms = {"gs:visitor:audit"})
    private String idCard;

    /** 姓名 */
    private String realName;

    /** 关联的访问员 */
    private Long visitorId;

    /** 拉黑原因 */
    private String reason;

    /** 状态：0 生效，1 已解除 */
    private String status;

    /** 解除人 */
    private Long releaseBy;

    /** 解除时间 */
    private Date releaseTime;

    /** 解除原因 */
    private String releaseReason;

    /** 创建时间 */
    private Date createTime;

    /** 解除人名称，只读显示字段 */
    @Translation(type = TransConstant.USER_ID_TO_NAME, mapper = "releaseBy")
    private String releaseByName;
}
