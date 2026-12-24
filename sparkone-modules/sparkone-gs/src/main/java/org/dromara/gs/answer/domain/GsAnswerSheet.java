package org.dromara.gs.answer.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

import java.util.Date;

/**
 * 答卷。交叉数据：带租户编号与访问员编号
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_answer_sheet")
public class GsAnswerSheet extends TenantEntity {

    /** 答卷编号 */
    @TableId(value = "sheet_id")
    private Long sheetId;
    private Long taskId;
    private Long visitorId;
    /** 问卷版本 */
    private Long versionId;
    /** 状态，见 GsSheetStatus */
    private String status;
    private Integer submitCount;
    private Date firstSubmitTime;
    private Date lastSubmitTime;
    private String returnReason;
    /** 续填回到的模块标识 */
    private String currentModule;
    /** 待确认候选题 JSON 数组，只有首项可以编辑 */
    private String pendingQuestions;
    /** 本次填写或补正已确认的题数 */
    private Integer completedCount;
}
