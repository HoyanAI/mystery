package org.dromara.web.domain.vo;

import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

/**
 * 租户总览仪表盘 VO。
 * <p>
 * 只包含系统级统计；业务看板由业务模块另行提供。
 *
 * @author SparkOne
 */
@Data
public class DashboardOverviewVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 租户编号 */
    private String tenantId;

    /** 品牌名称 */
    private String brandName;

    /** 品牌 LOGO 地址 */
    private String logoUrl;

    /** 租户内用户总数 */
    private Long userCount;

    /** 近 7 天活跃用户数 */
    private Long activeUserCount;
}
