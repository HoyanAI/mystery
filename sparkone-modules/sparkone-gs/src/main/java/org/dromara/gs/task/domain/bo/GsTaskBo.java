package org.dromara.gs.task.domain.bo;

import lombok.Data;

import java.util.List;

/**
 * 单店任务查询条件
 *
 * @author jin
 */
@Data
public class GsTaskBo {
    private Long projectId;
    private Long roundId;
    private String status;
    /** 项目详情按本轮有效邀请细分待分配状态。 */
    private boolean dispatchProgress;
    private List<String> statuses;
    private String city;
    private String region;
    /** 门店编码（模糊） */
    private String storeCode;
    private Long visitorId;
}
