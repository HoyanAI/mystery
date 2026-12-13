package org.dromara.gs.visitor.mapper;

import org.dromara.common.mybatis.core.mapper.BaseMapperPlus;
import org.dromara.gs.visitor.domain.GsBlacklist;
import org.dromara.gs.visitor.domain.vo.GsBlacklistVo;

/**
 * 平台黑名单 Mapper。gs_visitor_blacklist 是平台级表，不带租户条件
 *
 * @author jin
 */
public interface GsBlacklistMapper extends BaseMapperPlus<GsBlacklist, GsBlacklistVo> {
}
