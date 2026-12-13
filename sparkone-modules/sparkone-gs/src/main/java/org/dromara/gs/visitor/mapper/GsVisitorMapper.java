package org.dromara.gs.visitor.mapper;

import org.dromara.common.mybatis.core.mapper.BaseMapperPlus;
import org.dromara.gs.visitor.domain.GsVisitor;
import org.dromara.gs.visitor.domain.vo.GsVisitorProfileVo;

/**
 * 访问员 Mapper。gs_visitor 是平台级表，不带租户条件
 *
 * @author jin
 */
public interface GsVisitorMapper extends BaseMapperPlus<GsVisitor, GsVisitorProfileVo> {
}
