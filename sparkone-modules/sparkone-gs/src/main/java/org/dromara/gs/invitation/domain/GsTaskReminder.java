package org.dromara.gs.invitation.domain;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.dromara.common.tenant.core.TenantEntity;

import java.util.Date;

/**
 * 任务提醒去重记录。(task_id, kind, ready_time) 唯一，同一计时周期同一类提醒只发一次
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("gs_task_reminder")
public class GsTaskReminder extends TenantEntity {

    @TableId(value = "id")
    private Long id;
    private Long taskId;
    /** hours 或 days */
    private String kind;
    /** 发送时任务的计时起点 */
    private Date readyTime;
    private Date sentTime;
}
