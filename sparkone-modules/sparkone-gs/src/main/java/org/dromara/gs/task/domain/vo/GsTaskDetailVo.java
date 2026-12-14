package org.dromara.gs.task.domain.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serial;
import java.util.ArrayList;
import java.util.List;

/**
 * 任务详情：含调价记录与审计日志
 *
 * @author jin
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class GsTaskDetailVo extends GsTaskVo {

    @Serial
    private static final long serialVersionUID = 1L;

    private List<GsPriceAdjustVo> priceAdjusts = new ArrayList<>();
    private List<GsAuditLogVo> auditLogs = new ArrayList<>();
}
