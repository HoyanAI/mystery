package org.dromara.gs.visitor.domain.bo;

import io.github.linpeilie.annotations.AutoMapper;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.groups.Default;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.mybatis.core.domain.BaseEntity;
import org.dromara.gs.visitor.domain.GsBlacklist;

/**
 * 黑名单：查询条件和拉黑入参。拉黑时 visitorId 与 idCard 二选一
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@AutoMapper(target = GsBlacklist.class, reverseConvertGenerate = false)
public class GsBlacklistBo extends BaseEntity {

    /** 拉黑时的校验分组；查询不校验 reason */
    public interface Add extends Default {
    }

    /** 按访问员拉黑时的访问员编号 */
    private Long visitorId;

    /** 直接按身份证号拉黑时的身份证号 */
    @Size(max = 30, message = "身份证号长度不正确")
    private String idCard;

    /** 姓名 */
    @Size(max = 50, message = "姓名长度不能超过{max}个字符")
    private String realName;

    /** 拉黑原因（拉黑时必填） */
    @NotBlank(message = "拉黑原因不能为空", groups = Add.class)
    @Size(max = 500, message = "原因长度不能超过{max}个字符", groups = Add.class)
    private String reason;

    /** 状态：0 生效，1 已解除（查询用） */
    private String status;
}
