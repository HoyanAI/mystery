package org.dromara.gs.appeal.domain.vo;

import lombok.Data;

import java.util.Date;

/**
 * 申诉工单（列表行与详情共用的基础字段）。
 * 处理人、裁定人、关闭人的编号与姓名只对员工返回；ops_note 与 decision_note 对客户透明
 *
 * @author jin
 */
@Data
public class GsAppealVo {

    private Long appealId;
    private Long taskId;
    private Long roundId;
    private String roundName;
    private Long storeId;
    private String storeCode;
    private String storeName;
    private Integer reportVersionNo;
    private String content;
    private String status;
    private Long submitter;
    private String submitterName;
    private Date submitTime;
    private String opsNote;
    private Long opsBy;
    private String opsByName;
    private Date opsTime;
    private String decisionNote;
    private Long decidedBy;
    private String decidedByName;
    private Date decidedTime;
    private Integer newVersionNo;
    private String closeReason;
    private Long closedBy;
    private String closedByName;
    private Date closedTime;
}
