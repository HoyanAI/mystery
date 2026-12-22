package org.dromara.gs.store.domain;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.dromara.gs.store.domain.bo.GsStoreBo;

/** 门店库及选店的共同筛选条件。 */
public final class GsStoreFilters {

    private GsStoreFilters() {
    }

    public static LambdaQueryWrapper<GsStore> matching(GsStoreBo bo) {
        return new LambdaQueryWrapper<GsStore>()
            .like(StrUtil.isNotBlank(bo.getStoreCode()), GsStore::getStoreCode, bo.getStoreCode())
            .like(StrUtil.isNotBlank(bo.getStoreName()), GsStore::getStoreName, bo.getStoreName())
            .eq(StrUtil.isNotBlank(bo.getCity()), GsStore::getCity, bo.getCity())
            .eq(StrUtil.isNotBlank(bo.getRegion()), GsStore::getRegion, bo.getRegion())
            .eq(StrUtil.isNotBlank(bo.getSubRegion()), GsStore::getSubRegion, bo.getSubRegion())
            .orderByDesc(GsStore::getCreateTime).orderByAsc(GsStore::getStoreId);
    }
}
