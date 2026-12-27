package org.dromara.gs.visitor.domain.vo;

import cn.idev.excel.annotation.ExcelIgnoreUnannotated;
import cn.idev.excel.annotation.ExcelProperty;
import io.github.linpeilie.annotations.AutoMapper;
import lombok.Data;
import org.dromara.common.translation.annotation.Translation;
import org.dromara.common.translation.constant.TransConstant;
import org.dromara.common.sensitive.annotation.Sensitive;
import org.dromara.common.sensitive.core.SensitiveStrategy;
import org.dromara.gs.visitor.domain.GsVisitor;

import java.io.Serial;
import java.io.Serializable;
import java.util.Date;

/**
 * 访问员（后台）。不含密码；身份证号只有持有审核权限的人看全号，导出不含身份证号
 *
 * @author jin
 */
@Data
@ExcelIgnoreUnannotated
@AutoMapper(target = GsVisitor.class)
public class GsVisitorVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 访问员编号 */
    @ExcelProperty(value = "访问员编号")
    private Long visitorId;

    /** 手机号 */
    @ExcelProperty(value = "手机号")
    private String mobile;

    /** 邮箱 */
    @ExcelProperty(value = "邮箱")
    private String email;

    /** 昵称 */
    @ExcelProperty(value = "昵称")
    private String nickName;

    /** 真实姓名 */
    @ExcelProperty(value = "姓名")
    private String realName;

    /** 身份证号 */
    @Sensitive(strategy = SensitiveStrategy.ID_CARD, perms = {"gs:visitor:audit"})
    private String idCard;

    /** 城市 */
    @ExcelProperty(value = "城市")
    private String city;

    /** 认证状态 */
    @ExcelProperty(value = "认证状态")
    private String authStatus;

    /** 账号状态：0 正常，1 停用，2 已拉黑 */
    @ExcelProperty(value = "账号状态")
    private String status;

    /** 承诺书版本 */
    private String commitmentVersion;

    /** 承诺书签署时间 */
    private Date commitmentSignedTime;

    /** 提交认证时间 */
    private Date authSubmitTime;

    /** 审核人 */
    private Long authReviewBy;

    /** 审核时间 */
    private Date authReviewTime;

    /** 驳回原因 */
    private String authRejectReason;

    /** 通识考试通过时间，空表示未通过 */
    private Date examPassedTime;

    /** 已完成任务数 */
    @ExcelProperty(value = "已完成")
    private Integer completedCount;

    /** 被退回任务数 */
    private Integer returnedCount;

    /** 撤回任务数 */
    private Integer withdrawnCount;

    /** 放弃任务数 */
    private Integer abandonedCount;

    /** 最近执行日期 */
    private Date lastExecutedDate;

    /** 最后登录时间 */
    private Date loginDate;

    /** 注册时间 */
    @ExcelProperty(value = "注册时间")
    private Date createTime;

    /** 备注 */
    private String remark;

    /** 审核人名称，只读显示字段 */
    @Translation(type = TransConstant.USER_ID_TO_NAME, mapper = "authReviewBy")
    private String authReviewByName;
}
