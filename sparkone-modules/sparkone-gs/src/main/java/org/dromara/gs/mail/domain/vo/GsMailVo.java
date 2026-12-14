package org.dromara.gs.mail.domain.vo;

import java.util.Date;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

/**
 * 邮件记录（不含正文）
 *
 * @author jin
 */
@Data
public class GsMailVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 邮件记录编号 */
    private Long mailId;

    /** 收件地址 */
    private String toAddress;

    /** 主题 */
    private String subject;

    /** 业务类型 */
    private String bizType;

    /** 业务编号 */
    private Long bizId;

    /** 状态：sent、mocked、failed */
    private String status;

    /** 失败原因 */
    private String error;

    /** 发送时间 */
    private Date sendTime;
}
