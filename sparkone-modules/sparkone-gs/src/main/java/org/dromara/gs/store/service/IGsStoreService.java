package org.dromara.gs.store.service;

import org.dromara.common.excel.core.ExcelResult;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.gs.store.domain.bo.GsStoreBo;
import org.dromara.gs.store.domain.vo.GsStoreImportVo;
import org.dromara.gs.store.domain.vo.GsStoreVo;

import java.io.InputStream;
import java.util.Collection;
import java.util.List;

/**
 * 门店服务。后台方法开头都要求当前是品牌租户
 *
 * @author jin
 */
public interface IGsStoreService {

    /** 分页查询 */
    TableDataInfo<GsStoreVo> selectPage(GsStoreBo bo, PageQuery pageQuery);

    /** 不分页查询，用于导出 */
    List<GsStoreVo> selectList(GsStoreBo bo);

    /** 详情 */
    GsStoreVo selectById(Long storeId);

    /** 新增 */
    void insert(GsStoreBo bo);

    /** 修改 */
    void update(GsStoreBo bo);

    /** 删除；被用过的门店不能删除 */
    void deleteByIds(Collection<Long> storeIds);

    /** 启用停用 */
    void updateStatus(Long storeId, String status);

    /** 导入，返回结果说明 */
    String importData(InputStream input, boolean updateSupport);

    /** 客户门户：当前登录人可见的启用门店 */
    List<GsStoreVo> selectPortalStores();
}
