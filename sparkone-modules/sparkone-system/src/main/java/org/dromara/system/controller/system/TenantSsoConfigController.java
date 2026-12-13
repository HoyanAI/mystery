package org.dromara.system.controller.system;

import cn.dev33.satoken.annotation.SaCheckPermission;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.common.core.exception.ServiceException;
import org.dromara.common.core.utils.StringUtils;
import org.dromara.common.core.validate.AddGroup;
import org.dromara.common.core.validate.EditGroup;
import org.dromara.common.log.annotation.Log;
import org.dromara.common.log.enums.BusinessType;
import org.dromara.common.mybatis.core.page.PageQuery;
import org.dromara.common.mybatis.core.page.TableDataInfo;
import org.dromara.common.satoken.utils.LoginHelper;
import org.dromara.common.web.core.BaseController;
import org.dromara.system.domain.bo.SysTenantSsoConfigBo;
import org.dromara.system.domain.vo.SysTenantSsoConfigVo;
import org.dromara.system.domain.vo.SysTenantSsoSyncLogVo;
import org.dromara.system.service.ITenantSsoConfigService;
import org.dromara.system.service.ITenantSsoSyncLogService;
import org.dromara.system.service.ITenantSsoSyncService;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * 租户第三方登录/同步配置
 *
 * @author SparkOne
 */
@Validated
@RestController
@RequestMapping("/system/tenant/sso")
@RequiredArgsConstructor
public class TenantSsoConfigController extends BaseController {

    private final ITenantSsoConfigService tenantSsoConfigService;
    private final ITenantSsoSyncService tenantSsoSyncService;
    private final ITenantSsoSyncLogService tenantSsoSyncLogService;

    /**
     * 查询租户 SSO 配置列表
     *
     * <p>非超管：忽略入参，固定返回当前登录租户。
     * 超管：可指定 {@code tenantId} 跨租户查询；不传则取登录上下文。</p>
     */
    @SaCheckPermission("tenant:sso:query")
    @GetMapping("/list")
    public R<List<SysTenantSsoConfigVo>> listCurrent(@RequestParam(required = false) String tenantId) {
        return R.ok(tenantSsoConfigService.listByTenant(resolveTargetTenantId(tenantId)));
    }

    /**
     * 按主键查询 SSO 配置
     */
    @SaCheckPermission("tenant:sso:query")
    @GetMapping("/{id}")
    public R<SysTenantSsoConfigVo> getInfo(@NotNull(message = "主键不能为空") @PathVariable Long id) {
        return R.ok(tenantSsoConfigService.getById(id));
    }

    /**
     * 新增 SSO 配置
     */
    @SaCheckPermission("tenant:sso:edit")
    @Log(title = "租户SSO配置", businessType = BusinessType.INSERT)
    @PostMapping
    public R<Void> add(@Validated(AddGroup.class) @RequestBody SysTenantSsoConfigBo bo) {
        tenantSsoConfigService.saveOrUpdate(bo);
        return R.ok();
    }

    /**
     * 修改 SSO 配置
     */
    @SaCheckPermission("tenant:sso:edit")
    @Log(title = "租户SSO配置", businessType = BusinessType.UPDATE)
    @PutMapping
    public R<Void> edit(@Validated(EditGroup.class) @RequestBody SysTenantSsoConfigBo bo) {
        tenantSsoConfigService.saveOrUpdate(bo);
        return R.ok();
    }

    /**
     * 删除 SSO 配置
     */
    @SaCheckPermission("tenant:sso:edit")
    @Log(title = "租户SSO配置", businessType = BusinessType.DELETE)
    @DeleteMapping("/{id}")
    public R<Void> remove(@NotNull(message = "主键不能为空") @PathVariable Long id) {
        tenantSsoConfigService.delete(id);
        return R.ok();
    }

    /**
     * 手动触发指定平台的通讯录同步（异步执行）。
     *
     * <p>超管可指定 {@code tenantId} 跨租户触发；其他角色固定为登录租户。</p>
     */
    @SaCheckPermission("tenant:sso:sync")
    @Log(title = "租户SSO同步", businessType = BusinessType.OTHER)
    @PostMapping("/sync")
    public R<Void> sync(@NotBlank(message = "平台不能为空") @RequestParam String platform,
                        @RequestParam(required = false) String tenantId) {
        String targetTenantId = resolveTargetTenantId(tenantId);
        CompletableFuture.runAsync(() -> tenantSsoSyncService.sync(targetTenantId, platform, "MANUAL"));
        return R.ok("已提交同步任务", null);
    }

    /**
     * 分页查询 SSO 同步日志
     *
     * <p>超管可指定 {@code tenantId} 跨租户查看；其他角色固定为登录租户。</p>
     */
    @SaCheckPermission("tenant:sso:query")
    @GetMapping("/sync/logs")
    public TableDataInfo<SysTenantSsoSyncLogVo> syncLogs(@RequestParam(required = false) String platform,
                                                         @RequestParam(required = false) String tenantId,
                                                         PageQuery pageQuery) {
        return tenantSsoSyncLogService.page(resolveTargetTenantId(tenantId), platform, pageQuery);
    }

    /**
     * 解析目标租户 ID：
     * <ul>
     *   <li>未传 / 与登录租户一致 → 直接使用登录租户</li>
     *   <li>与登录租户不一致：必须是超管，否则 403</li>
     * </ul>
     */
    private String resolveTargetTenantId(String tenantId) {
        String currentTenant = LoginHelper.getTenantId();
        if (StringUtils.isBlank(tenantId) || tenantId.equals(currentTenant)) {
            return currentTenant;
        }
        if (!LoginHelper.isSuperAdmin()) {
            throw new ServiceException("无权访问其他租户的 SSO 数据");
        }
        return tenantId;
    }

}
