package org.dromara.gs.mail.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

import java.util.Date;

/**
 * 邮件记录。租户级
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_mail_log")
public class GsMailLog extends TenantEntity {

    @TableId(value = "mail_id")
    private Long mailId;
    private String toAddress;
    private String subject;
    /** 纯文本正文 */
    private String content;
    private String bizType;
    private Long bizId;
    /** sent、mocked、failed */
    private String status;
    private String error;
    private Date sendTime;
}
