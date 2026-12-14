package org.dromara.gs.mail.domain.bo;

import lombok.Data;

/**
 * 邮件记录查询条件
 *
 * @author jin
 */
@Data
public class GsMailBo {

    /** 收件地址（模糊） */
    private String toAddress;

    /** 业务类型 */
    private String bizType;

    /** 业务编号 */
    private Long bizId;

    /** 状态 */
    private String status;
}
