package org.dromara.gs.visitor.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.encrypt.annotation.EncryptField;
import org.dromara.common.mybatis.core.domain.BaseEntity;

import java.util.Date;

/**
 * 访问员。平台级实体，不属于任何租户，表在 tenant.excludes 里（02 实体与闭环梳理第 4 节）。
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_visitor")
public class GsVisitor extends BaseEntity {

    /** 访问员编号 */
    @TableId
    private Long visitorId;

    /** 手机号，登录账号，平台内唯一 */
    private String mobile;

    /** 邮箱，接收邀请和提醒 */
    private String email;

    /** 密码（BCrypt） */
    private String password;

    /** 昵称 */
    private String nickName;

    /** 认证状态，见 GsVisitorConstants */
    private String authStatus;

    /** 账号状态：0 正常，1 停用，2 已拉黑 */
    private String status;

    /** 真实姓名 */
    private String realName;

    /** 身份证号（加密存储） */
    @EncryptField
    private String idCard;

    /** 身份证号规范化后的 HMAC-SHA256，用于判重和黑名单匹配 */
    private String idCardHash;

    /** 常驻城市 */
    private String city;

    /** 签署的承诺书版本 */
    private String commitmentVersion;

    /** 承诺书签署时间 */
    private Date commitmentSignedTime;

    /** 最近一次提交认证时间 */
    private Date authSubmitTime;

    /** 审核人 */
    private Long authReviewBy;

    /** 审核时间 */
    private Date authReviewTime;

    /** 驳回原因 */
    private String authRejectReason;

    /** 通识考试通过时间，空表示未通过 */
    private Date examPassedTime;

    /** 通识考试通过时的试卷版本 */
    private Long examVersionId;

    /** 已完成任务数 */
    private Integer completedCount;

    /** 被退回任务数 */
    private Integer returnedCount;

    /** 主动撤回任务数 */
    private Integer withdrawnCount;

    /** 放弃（超时）任务数 */
    private Integer abandonedCount;

    /** 最近执行日期 */
    private Date lastExecutedDate;

    /** 最后登录 IP */
    private String loginIp;

    /** 最后登录时间 */
    private Date loginDate;

    /** 删除标志：0 存在，1 删除 */
    @TableLogic
    private String delFlag;

    /** 备注 */
    private String remark;
}
