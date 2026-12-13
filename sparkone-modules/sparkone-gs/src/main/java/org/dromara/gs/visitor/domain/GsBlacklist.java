package org.dromara.gs.visitor.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.encrypt.annotation.EncryptField;
import org.dromara.common.mybatis.core.domain.BaseEntity;

import java.util.Date;

/**
 * 平台黑名单。平台级实体，不属于任何租户，表在 tenant.excludes 里
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_visitor_blacklist")
public class GsBlacklist extends BaseEntity {

    /** 黑名单编号 */
    @TableId
    private Long blacklistId;

    /** 身份证号规范化后的 HMAC-SHA256 */
    private String idCardHash;

    /** 身份证号（加密存储） */
    @EncryptField
    private String idCard;

    /** 姓名 */
    private String realName;

    /** 关联的访问员，直接按身份证号拉黑时可能为空 */
    private Long visitorId;

    /** 拉黑原因 */
    private String reason;

    /** 拉黑前访问员的账号状态，解除时恢复；为空按 0 */
    private String visitorPrevStatus;

    /** 状态：0 生效，1 已解除 */
    private String status;

    /** 解除人 */
    private Long releaseBy;

    /** 解除时间 */
    private Date releaseTime;

    /** 解除原因 */
    private String releaseReason;
}
