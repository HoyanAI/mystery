package org.dromara.gs.customer.service;

import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.gs.customer.domain.bo.GsCustomerAuthBo;
import org.dromara.gs.customer.domain.bo.GsCustomerBo;
import org.dromara.gs.customer.domain.vo.GsCustomerStoreOptionVo;
import org.dromara.gs.customer.domain.vo.GsCustomerVo;
import org.dromara.gs.store.domain.bo.GsStoreBo;

import java.util.List;

/**
 * 客户账号服务。客户账号是品牌租户里带 gs_customer 角色的 sys_user，所有方法要求当前是品牌租户
 *
 * @author jin
 */
public interface IGsCustomerService {

    /** 客户角色键 */
    String CUSTOMER_ROLE_KEY = "gs_customer";

    /** 分页列表 */
    TableDataInfo<GsCustomerVo> selectPage(GsCustomerBo bo, PageQuery pageQuery);

    /** 详情，含已授权门店编号 */
    GsCustomerVo selectById(Long userId);

    /** 新增客户账号：建 sys_user、赋客户角色、建资料 */
    void add(GsCustomerBo bo);

    /** 修改资料与权限开关 */
    void update(GsCustomerBo bo);

    /** 启用停用 */
    void updateStatus(Long userId, String status);

    /** 重置密码 */
    void resetPassword(Long userId, String password);

    /** 原授权编号，包含已停用但仍保留授权的门店 */
    List<Long> selectStoreIds(Long userId);

    /** 授权候选，仅当前品牌的启用门店 */
    TableDataInfo<GsCustomerStoreOptionVo> selectStoreOptions(GsStoreBo bo, PageQuery pageQuery);

    /** 批量授权 */
    void authorizeStores(GsCustomerAuthBo bo);
}
