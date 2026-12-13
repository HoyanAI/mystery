package org.dromara.gs.customer.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

/**
 * 客户账号资料。租户级实体，主键就是 sys_user 的用户编号
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_customer_profile")
public class GsCustomerProfile extends TenantEntity {

    /** 用户编号，对应 sys_user.user_id */
    @TableId(value = "user_id", type = IdType.INPUT)
    private Long userId;

    /** 账号类型：main 总账号，sub 子账号 */
    private String accountKind;

    /** 是否可查看录音：0 否，1 是 */
    private String audioAllowed;

    /** 是否可查看附件：0 否，1 是 */
    private String attachmentAllowed;

    /** 是否可发起申诉：0 否，1 是 */
    private String appealAllowed;
}
