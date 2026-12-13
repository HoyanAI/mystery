package org.dromara.gs.store.service;

import java.util.Collection;

/**
 * 门店使用情况检查：被用过（例如被轮次选中）的门店只能停用，不能删除。
 * B7 之前没有轮次，默认实现一律返回“未使用”，B7 提供自己的实现后默认实现自动退出。
 *
 * @author jin
 */
public interface GsStoreUsageChecker {

    /**
     * 这些门店里是否有任何一个被用过
     *
     * @param storeIds 门店编号
     */
    boolean isUsed(Collection<Long> storeIds);
}
