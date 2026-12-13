package org.dromara.gs.customer.domain.bo;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.validation.groups.Default;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.mybatis.core.domain.BaseEntity;

/**
 * 客户账号入参与查询条件
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class GsCustomerBo extends BaseEntity {

    /** 新增时的校验分组 */
    public interface Add extends Default {
    }

    /** 用户编号（修改、查询用） */
    private Long userId;

    /** 登录账号（新增必填） */
    @NotBlank(message = "登录账号不能为空", groups = Add.class)
    @Size(max = 64, message = "登录账号长度不能超过{max}个字符")
    private String userName;

    /** 昵称 */
    @NotBlank(message = "昵称不能为空", groups = Add.class)
    @Size(max = 64, message = "昵称长度不能超过{max}个字符")
    private String nickName;

    /** 初始密码（仅新增） */
    @NotBlank(message = "密码不能为空", groups = Add.class)
    @Size(min = 5, max = 20, message = "密码长度必须在{min}到{max}个字符之间", groups = Add.class)
    private String password;

    /** 手机号 */
    @Pattern(regexp = "^$|^1[3-9]\\d{9}$", message = "手机号码格式不正确")
    private String phonenumber;

    /** 邮箱 */
    @Email(message = "邮箱格式不正确")
    @Size(max = 50, message = "邮箱长度不能超过{max}个字符")
    private String email;

    /** 账号状态：0 正常，1 停用（查询用） */
    private String status;

    /** 账号类型：main 总账号，sub 子账号 */
    @Pattern(regexp = "^(main|sub)?$", message = "账号类型取值不正确")
    private String accountKind;

    /** 是否可查看录音：0 否，1 是 */
    @Pattern(regexp = "^[01]?$", message = "录音权限取值不正确")
    private String audioAllowed;

    /** 是否可查看附件：0 否，1 是 */
    @Pattern(regexp = "^[01]?$", message = "附件权限取值不正确")
    private String attachmentAllowed;

    /** 是否可发起申诉：0 否，1 是 */
    @Pattern(regexp = "^[01]?$", message = "申诉权限取值不正确")
    private String appealAllowed;
}
