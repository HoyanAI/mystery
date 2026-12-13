package org.dromara.gs.customer.domain.vo;

import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.util.Date;
import java.util.List;

/**
 * 客户账号返回对象：sys_user 加上资料；列表带 storeCount，详情带 storeIds
 *
 * @author jin
 */
@Data
public class GsCustomerVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private Long userId;
    private String userName;
    private String nickName;
    private String phonenumber;
    private String email;
    /** 账号状态：0 正常，1 停用 */
    private String status;
    /** 账号类型：main 总账号，sub 子账号 */
    private String accountKind;
    private String audioAllowed;
    private String attachmentAllowed;
    private String appealAllowed;
    private Date createTime;
    /** 已授权门店数（列表） */
    private Long storeCount;
    /** 已授权门店编号（详情） */
    private List<Long> storeIds;
}
