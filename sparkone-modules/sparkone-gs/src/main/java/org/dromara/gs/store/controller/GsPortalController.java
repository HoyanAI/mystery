package org.dromara.gs.store.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.domain.R;
import org.dromara.common.web.core.BaseController;
import org.dromara.gs.store.domain.vo.GsStoreVo;
import org.dromara.gs.store.service.IGsStoreService;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 客户门户（客户登录使用）
 *
 * @author jin
 */
@Validated
@RequiredArgsConstructor
@RestController
@RequestMapping("/gs/portal")
public class GsPortalController extends BaseController {

    private final IGsStoreService storeService;

    /**
     * 本账号可见的启用门店：客户为授权门店（授权为空返回空列表），员工为当前租户全部启用门店
     */
    @SaCheckPermission("gs:portal:view")
    @GetMapping("/stores")
    public R<List<GsStoreVo>> stores() {
        return R.ok(storeService.selectPortalStores());
    }
}
