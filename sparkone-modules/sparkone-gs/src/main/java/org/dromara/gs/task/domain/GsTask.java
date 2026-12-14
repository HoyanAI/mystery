package org.dromara.gs.task.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

import java.math.BigDecimal;
import java.util.Date;

/**
 * 单店任务。租户级，不可删除，只能取消
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_task")
public class GsTask extends TenantEntity {

    /** 任务编号 */
    @TableId(value = "task_id")
    private Long taskId;
    private Long roundId;
    private Long projectId;
    private Long storeId;
    /** 门店快照 */
    private String storeCode;
    private String storeName;
    private String province;
    private String city;
    private String region;
    private String subRegion;
    private String address;
    /** 基准价 */
    private BigDecimal basePrice;
    /** 最终单价 */
    private BigDecimal finalPrice;
    /** 问卷版本 */
    private Long versionId;
    /** 承接人（访问员），可空 */
    private Long visitorId;
    /** 状态，见 GsTaskStatus */
    private String status;
    /** 当前审核步骤 */
    private String currentStep;
    /** 进入待执行的时间 */
    private Date readyTime;
    /** 确认承接人的时间，撤回时清空 */
    private Date assignedTime;
    /** 取消原因 */
    private String cancelReason;
    /** 是否被 QC 抽中（进入 QC 步骤时确定） */
    private Boolean qcSampled;
    /** 放行时间 */
    private Date releasedTime;
}
