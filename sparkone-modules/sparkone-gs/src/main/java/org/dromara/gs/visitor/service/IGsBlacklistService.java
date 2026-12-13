package org.dromara.gs.visitor.service;

import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.gs.visitor.domain.bo.GsBlacklistBo;
import org.dromara.gs.visitor.domain.vo.GsBlacklistVo;

/**
 * 平台黑名单服务（平台级数据，不受租户切换影响）
 *
 * @author jin
 */
public interface IGsBlacklistService {

    /** 分页查询 */
    TableDataInfo<GsBlacklistVo> selectPage(GsBlacklistBo bo, PageQuery pageQuery);

    /** 拉黑：按访问员或直接按身份证号，命中的访问员状态改为已拉黑 */
    void add(GsBlacklistBo bo);

    /** 解除：被拉黑的访问员恢复为正常 */
    void release(Long blacklistId, String reason);
}
