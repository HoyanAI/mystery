package org.dromara.gs.config.service;

import org.dromara.gs.config.domain.bo.GsConfigBo;
import org.dromara.gs.config.domain.vo.GsConfigVo;

/**
 * 租户配置服务
 *
 * @author jin
 */
public interface IGsConfigService {

    /**
     * 当前租户的配置，没有记录时返回默认值
     */
    GsConfigVo get();

    /**
     * 保存配置（没有记录则新建），只影响之后发布的轮次
     */
    void save(GsConfigBo bo);
}
