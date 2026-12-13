package org.dromara.gs.store.mapper;

import org.dromara.common.mybatis.core.mapper.BaseMapperPlus;
import org.dromara.gs.store.domain.GsStore;
import org.dromara.gs.store.domain.vo.GsStoreVo;

/**
 * 门店 Mapper。gs_store 是租户级表，租户条件由框架自动加
 *
 * @author jin
 */
public interface GsStoreMapper extends BaseMapperPlus<GsStore, GsStoreVo> {
}
