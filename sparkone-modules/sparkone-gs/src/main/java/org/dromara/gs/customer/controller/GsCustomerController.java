package org.dromara.gs.customer.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.common.log.annotation.Log;
import org.dromara.common.log.enums.BusinessType;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.common.web.core.BaseController;
import org.dromara.gs.customer.domain.bo.GsCustomerAuthBo;
import org.dromara.gs.customer.domain.bo.GsCustomerBo;
import org.dromara.gs.customer.domain.bo.GsCustomerPasswordBo;
import org.dromara.gs.customer.domain.bo.GsCustomerStatusBo;
import org.dromara.gs.customer.domain.vo.GsCustomerStoreOptionVo;
import org.dromara.gs.customer.domain.vo.GsCustomerVo;
import org.dromara.gs.customer.service.IGsCustomerService;
import org.dromara.gs.store.domain.bo.GsStoreBo;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 客户账号（后台）。员工需先切换到品牌租户
 *
 * @author jin
 */
@Validated
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/customer")
public class GsCustomerController extends BaseController {

    private final IGsCustomerService customerService;

    /**
     * 当前租户的客户账号分页列表，带已授权门店数
     */
    @SaCheckPermission("gs:customer:list")
    @GetMapping("/list")
    public TableDataInfo<GsCustomerVo> list(GsCustomerBo bo, PageQuery pageQuery) {
        return customerService.selectPage(bo, pageQuery);
    }

    /**
     * 客户账号详情，含已授权门店编号
     *
     * @param userId 用户编号
     */
    @SaCheckPermission("gs:customer:query")
    @GetMapping("/{userId}")
    public R<GsCustomerVo> getInfo(@PathVariable Long userId) {
        return R.ok(customerService.selectById(userId));
    }

    /**
     * 新增客户账号
     */
    @SaCheckPermission("gs:customer:add")
    @Log(title = "客户账号", businessType = BusinessType.INSERT, excludeParamNames = {"password"})
    @PostMapping
    public R<Void> add(@Validated(GsCustomerBo.Add.class) @RequestBody GsCustomerBo bo) {
        customerService.add(bo);
        return R.ok();
    }

    /**
     * 修改客户资料与权限开关
     */
    @SaCheckPermission("gs:customer:edit")
    @Log(title = "客户账号", businessType = BusinessType.UPDATE)
    @PutMapping
    public R<Void> edit(@Validated @RequestBody GsCustomerBo bo) {
        customerService.update(bo);
        return R.ok();
    }

    /**
     * 启用停用
     *
     * @param userId 用户编号
     */
    @SaCheckPermission("gs:customer:edit")
    @Log(title = "客户账号", businessType = BusinessType.UPDATE)
    @PutMapping("/{userId}/status")
    public R<Void> changeStatus(@PathVariable Long userId, @Validated @RequestBody GsCustomerStatusBo bo) {
        customerService.updateStatus(userId, bo.getStatus());
        return R.ok();
    }

    /**
     * 重置密码
     *
     * @param userId 用户编号
     */
    @SaCheckPermission("gs:customer:resetPwd")
    @Log(title = "客户账号", businessType = BusinessType.UPDATE, excludeParamNames = {"password"})
    @PutMapping("/{userId}/password")
    public R<Void> resetPwd(@PathVariable Long userId, @Validated @RequestBody GsCustomerPasswordBo bo) {
        customerService.resetPassword(userId, bo.getPassword());
        return R.ok();
    }

    /** 单户授权回填，只返回该客户的已授权门店编号 */
    @SaCheckPermission("gs:customer:auth")
    @GetMapping("/{userId}/storeIds")
    public R<List<Long>> storeIds(@PathVariable Long userId) {
        return R.ok(customerService.selectStoreIds(userId));
    }

    /** 单户与批量授权共用的启用门店候选 */
    @SaCheckPermission("gs:customer:auth")
    @GetMapping("/storeOptions")
    public TableDataInfo<GsCustomerStoreOptionVo> storeOptions(GsStoreBo bo, PageQuery pageQuery) {
        return customerService.selectStoreOptions(bo, pageQuery);
    }

    /**
     * 批量门店授权：add 追加，remove 移除，replace 覆盖
     */
    @SaCheckPermission("gs:customer:auth")
    @Log(title = "客户账号", businessType = BusinessType.GRANT)
    @PutMapping("/stores")
    public R<Void> authorizeStores(@Validated @RequestBody GsCustomerAuthBo bo) {
        customerService.authorizeStores(bo);
        return R.ok();
    }
}
