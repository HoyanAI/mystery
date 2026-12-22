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
    private List<String> statuses;
    private String city;
    private String region;
    /** 门店编码（模糊） */
    private String storeCode;
    private Long visitorId;
}
